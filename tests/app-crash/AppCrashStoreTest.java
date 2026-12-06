// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.home.safemode;

import android.content.Context;
import android.content.Intent;

public class AppCrashStoreTest {
    private static void check(boolean result, String failure) {
        if (!result) throw new AssertionError(failure);
    }

    public static void main(String[] args) throws Exception {
        Context context = new Context();
        check(AppCrashStore.pendingIntent(context) == null, "fresh store pending");
        Throwable bad = new IllegalStateException("界".repeat(250_000));
        StackTraceElement[] frames = new StackTraceElement[500];
        java.util.Arrays.fill(frames, new StackTraceElement("Owner", "render", "Layout.java", 37));
        bad.setStackTrace(frames);
        AppCrashStore.persist(context, bad);
        Intent first = AppCrashStore.pendingIntent(context);
        check(first != null, "pending bit missing");
        check(first.extras.size() == 1 && first.extras.values().iterator().next().toString().length() < 64,
            "crash launch carries more than a small record reference");
        check(context.prefs.values.values().stream().noneMatch(v -> v instanceof String s && s.length() > 32 * 1024),
            "saved field exceeds bound");

        var recovered = AppCrashStore.readAndAcknowledge(context, first);
        String stack = recovered.stack();
        check(stack.contains("Owner.render(Layout.java:37)") && stack.length() <= 32 * 1024, "bounded stack lacks top frame");
        check(AppCrashStore.pendingIntent(context) == null, "recovery did not consume the pending flag");
        check(recovered.equals(AppCrashStore.readAndAcknowledge(context, first)), "rotation lost the already opened record");

        AppCrashStore.persist(context, new RuntimeException("new"));
        check(AppCrashStore.readAndAcknowledge(context, first) == null, "stale Intent obtained a different record");
        check(AppCrashStore.pendingIntent(context) != null, "stale Intent acknowledged the new record");
        AppCrashStore.clear(context);
        check(AppCrashStore.pendingIntent(context) == null, "clear left a pending crash");

        context.prefs.values.put("pending", true);
        context.prefs.values.put("stack", "legacy stack");
        var legacy = AppCrashStore.readAndAcknowledge(context, AppCrashStore.pendingIntent(context));
        check("legacy stack".equals(legacy.stack()), "old pending preferences not recovered");
        context.prefs.unreadable = true;
        check(AppCrashStore.pendingIntent(context) == null && AppCrashStore.readAndAcknowledge(context, first) == null,
            "unreadable store did not fall back");
        context.prefs.unreadable = false;
        AppCrashStore.persist(context, new RuntimeException("show even when acknowledgement fails"));
        context.prefs.editorUnavailable = true;
        check(AppCrashStore.readAndAcknowledge(context, AppCrashStore.pendingIntent(context)) != null,
            "acknowledgement failure hid the report");
        context.prefs.editorUnavailable = false;
        context.prefs.values.put("pending", "bad type");
        check(AppCrashStore.pendingIntent(context) == null, "malformed pending bit accepted");
        check(AppCrashStore.readAndAcknowledge(context, new Intent(context, Object.class)) == null, "missing record id should fall back");
        System.out.println("PASS: bounded crash fields, small Intent, rotation, stale id, clear and legacy record");
    }
}
