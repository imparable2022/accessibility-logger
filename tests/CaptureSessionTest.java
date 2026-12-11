package com.davidebove.android.accessibilitylogger;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class CaptureSessionTest {
    public static void main(String[] args) {
        Set<String> apps = new HashSet<>(Collections.singleton("test.mooneva"));
        CaptureSession selected = new CaptureSession("selected", 10, apps, false, true, true);
        apps.clear();
        check(selected.permits("test.mooneva", "logger"), "scope is snapshotted");
        check(!selected.permits("test.other", "logger"), "unselected app excluded");
        check(selected.labels && selected.interactions, "opt-ins retained");
        check(!selected.expired(9) && selected.expired(10), "exact deadline");
        CaptureSession all = new CaptureSession("all", 10, Collections.emptySet(), true, false, false);
        check(all.permits("test.other", "logger"), "all apps mode");
        check(all.labels && all.interactions, "global mode captures labels and interactions");
        check(!all.permits("logger", "logger"), "logger excludes itself");
        check(!all.permits("", "logger"), "unknown package excluded");
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
