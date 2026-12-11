package com.davidebove.android.accessibilitylogger;

import java.util.Set;
import java.util.HashSet;
import java.util.Collections;

/** Immutable scope; labels are captured only for an explicitly started session. */
final class CaptureSession {
    final String id;
    final long endAt;
    final Set<String> packages;
    final boolean allApps, labels, interactions, notifications;

    CaptureSession(String id, long endAt, Set<String> packages, boolean allApps,
                   boolean labels, boolean interactions, boolean notifications) {
        this.id = id;
        this.endAt = endAt;
        this.packages = Collections.unmodifiableSet(new HashSet<>(packages));
        this.allApps = allApps;
        this.labels = labels || allApps;
        this.interactions = interactions || allApps;
        this.notifications = notifications;
    }

    boolean permits(String pkg, String self) {
        return !pkg.isEmpty() && !pkg.equals(self) && (allApps || packages.contains(pkg));
    }

    boolean permitsNotification(String pkg, String self) {
        return notifications && permits(pkg, self);
    }

    boolean expired(long now) { return now >= endAt; }
}
