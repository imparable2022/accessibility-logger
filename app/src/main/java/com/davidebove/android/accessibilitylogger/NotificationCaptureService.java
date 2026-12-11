package com.davidebove.android.accessibilitylogger;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Receives only notifications explicitly exposed by Android's notification access. */
public final class NotificationCaptureService extends NotificationListenerService {
    private static boolean connected;
    static boolean connected() { return connected; }

    @Override public void onListenerConnected() { connected = true; }
    @Override public void onListenerDisconnected() { connected = false; }
    @Override public void onDestroy() {
        connected = false;
        super.onDestroy();
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        LoggerService logger = LoggerService.active;
        if (!connected || logger == null || notification == null
                || !logger.canRecordNotification(notification.getPackageName())) return;
        Notification content = notification.getNotification();
        if (content == null) return;
        Bundle extras = content.extras;
        if (extras == null) return;
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (text == null || text.length() == 0) text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (text == null || text.length() == 0) {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) {
                StringBuilder combined = new StringBuilder();
                for (CharSequence line : lines) {
                    if (line == null) continue;
                    if (combined.length() > 0) combined.append('\n');
                    combined.append(NotificationText.clip(line, 300));
                    if (combined.length() >= 300) break;
                }
                text = combined;
            }
        }
        logger.recordNotification(notification.getPackageName(), notification.getPostTime(), title, text,
                content.visibility == Notification.VISIBILITY_SECRET);
    }
}
