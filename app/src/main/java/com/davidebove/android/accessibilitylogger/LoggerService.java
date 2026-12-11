package com.davidebove.android.accessibilitylogger;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Set;
import java.util.UUID;

public class LoggerService extends AccessibilityService {
    private static final String TAG = "A11yFocusLog";
    private static final long DURATION = 10 * 60 * 1000L;
    private static final int FOCUS = AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED
            | AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED;
    private static final int WINDOWS = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            | AccessibilityEvent.TYPE_WINDOWS_CHANGED;
    private static final int INTERACTIONS = AccessibilityEvent.TYPE_VIEW_CLICKED
            | AccessibilityEvent.TYPE_VIEW_SCROLLED;
    static LoggerService active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private CaptureSession session;
    private long sequence;
    private boolean lastFocusInScope;
    private final Runnable timeout = () -> stop("timeout");

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        active = this;
        configure();
    }

    @Override public void onDestroy() {
        stop("service_stopped");
        if (active == this) active = null;
        super.onDestroy();
    }

    boolean recording() { return session != null; }

    void start(Set<String> packages, boolean all, boolean labels, boolean interactions, boolean notifications) {
        if (!all && packages.isEmpty()) throw new IllegalArgumentException("No apps selected");
        stop("restarted");
        session = new CaptureSession(UUID.randomUUID().toString(),
                SystemClock.elapsedRealtime() + DURATION, packages, all, labels, interactions, notifications);
        sequence = 0;
        lastFocusInScope = false;
        configure();
        emit("capture_started", "", null, null);
        handler.postDelayed(timeout, DURATION);
    }

    void stop(String reason) {
        if (session == null) return;
        emit("capture_stopped", "", null, reason);
        session = null;
        handler.removeCallbacks(timeout);
        configure();
    }

    private void configure() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        info.eventTypes = session == null ? 0 : session.allApps
                ? AccessibilityEvent.TYPES_ALL_MASK
                : FOCUS | WINDOWS | (session.interactions ? INTERACTIONS : 0);
        // Keep boundary events, even from unselected apps; never export their identity or node.
        info.packageNames = null;
        setServiceInfo(info);
    }

    @Override public void onInterrupt() { stop("interrupted"); }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (session == null || event == null) return;
        if (session.expired(SystemClock.elapsedRealtime())) { stop("timeout"); return; }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard == null || keyguard.isKeyguardLocked()) { stop("locked"); return; }

        String eventPackage = str(event.getPackageName());
        int type = event.getEventType();
        if (!session.allApps && (type & (FOCUS | WINDOWS | INTERACTIONS)) == 0) return;
        boolean permitted = session.permits(eventPackage, getPackageName());
        if ((type & (FOCUS | WINDOWS)) != 0) {
            // Prefer the live accessibility focus for the "where am I?" lane.
            AccessibilityNodeInfo current = findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            try {
                String currentPackage = current == null ? "" : str(current.getPackageName());
                // A stale focus from the previous window must not be treated as current.
                boolean matchesWindow = current != null && event.getWindowId() == current.getWindowId();
                boolean inScope = matchesWindow && session.permits(currentPackage, getPackageName());
                boolean wasInScope = lastFocusInScope;
                lastFocusInScope = inScope;
                if (!permitted && !inScope && !wasInScope) return;
                String kind = type == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED
                        ? "focus_gained" : type == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED
                        ? "focus_cleared" : "window_changed";
                if (type == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED && permitted) {
                    AccessibilityNodeInfo source = event.getSource();
                    try {
                        if (source != null && !eventPackage.equals(str(source.getPackageName()))) {
                            emit(kind, eventPackage, null, "unknown_source");
                        } else {
                            emit(kind, eventPackage, source, source == null ? "unknown_source" : null);
                        }
                    } finally { recycle(source); }
                } else {
                    emit(kind, permitted ? eventPackage : "", null, null);
                }
                emit("current_focus", inScope ? currentPackage : "", inScope ? current : null,
                        inScope ? null : "not_confirmed");
            } finally { recycle(current); }
        } else if (permitted) {
            String kind = type == AccessibilityEvent.TYPE_VIEW_CLICKED ? "clicked"
                    : type == AccessibilityEvent.TYPE_VIEW_SCROLLED ? "scrolled"
                    : AccessibilityEvent.eventTypeToString(type);
            // Record the event type for text/notification events, not their payload.
            AccessibilityNodeInfo source = (type & INTERACTIONS) != 0 ? event.getSource() : null;
            try {
                if (source != null && !eventPackage.equals(str(source.getPackageName()))) {
                    emit(kind, eventPackage, null, "unknown_source");
                } else {
                    emit(kind, eventPackage, source, null);
                }
            } finally { recycle(source); }
        }
    }

    boolean canRecordNotification(String pkg) {
        if (session == null) return false;
        if (session.expired(SystemClock.elapsedRealtime())) { stop("timeout"); return false; }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard == null || keyguard.isKeyguardLocked()) { stop("locked"); return false; }
        return session.permitsNotification(pkg, getPackageName());
    }

    void recordNotification(String pkg, long postTime, CharSequence title, CharSequence text,
                            boolean secret) {
        if (!canRecordNotification(pkg)) return;
        try {
            JSONObject record = baseRecord("notification_posted");
            record.put("package", pkg).put("posted_at_ms", postTime);
            String safeTitle = NotificationText.clip(title, 120);
            String safeText = NotificationText.clip(text, 300);
            if (secret || NotificationText.looksLikeCredential(
                    title == null ? "" : title.toString(), text == null ? "" : text.toString())) {
                record.put("redacted", true);
            } else {
                if (!safeTitle.isEmpty()) record.put("title", safeTitle);
                if (!safeText.isEmpty()) record.put("text", safeText);
                if (safeTitle.isEmpty() && safeText.isEmpty()) record.put("state", "content_unavailable");
            }
            Log.i(TAG, record.toString());
        } catch (JSONException ignored) {
            // Do not emit unstructured content.
        }
    }

    private JSONObject baseRecord(String kind) throws JSONException {
        return new JSONObject().put("schema", 1).put("session", session.id)
                .put("sequence", ++sequence).put("kind", kind)
                .put("time_ms", System.currentTimeMillis())
                .put("elapsed_ms", SystemClock.elapsedRealtime());
    }

    private void emit(String kind, String pkg, AccessibilityNodeInfo node, String state) {
        try {
            JSONObject record = baseRecord(kind);
            if (!pkg.isEmpty()) record.put("package", pkg);
            if (state != null) record.put("state", state);
            if (node != null) {
                boolean sensitive = node.isPassword() || node.isEditable()
                        || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive());
                record.put("class", str(node.getClassName())).put("window_id", node.getWindowId())
                        .put("clickable", node.isClickable()).put("selected", node.isSelected());
                if (!sensitive && session.labels) {
                    putIfPresent(record, "view_id", node.getViewIdResourceName());
                    putIfPresent(record, "text", node.getText());
                    putIfPresent(record, "description", node.getContentDescription());
                    if (Build.VERSION.SDK_INT >= 30) putIfPresent(record, "state_description", node.getStateDescription());
                    if (Build.VERSION.SDK_INT >= 33) putIfPresent(record, "node_id", node.getUniqueId());
                } else if (sensitive) {
                    record.put("redacted", true);
                }
            }
            Log.i(TAG, record.toString());
        } catch (JSONException ignored) {
            // Do not emit unstructured data if serialization fails.
        }
    }

    private static void putIfPresent(JSONObject j, String key, CharSequence value) throws JSONException {
        String text = str(value);
        if (!text.isEmpty()) j.put(key, text.substring(0, Math.min(text.length(), 100)));
    }

    private static String str(CharSequence value) { return value == null ? "" : value.toString(); }

    @SuppressWarnings("deprecation")
    private static void recycle(AccessibilityNodeInfo node) {
        if (node != null && Build.VERSION.SDK_INT < 33) node.recycle();
    }
}
