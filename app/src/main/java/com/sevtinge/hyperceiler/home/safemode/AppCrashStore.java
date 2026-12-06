/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.home.safemode;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Map;
import java.util.UUID;

public final class AppCrashStore {

    private static final String PREFS_NAME = "app_crash_store";
    private static final String KEY_PENDING = "pending";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_TYPE = "type";
    private static final String KEY_FILE = "file";
    private static final String KEY_CLASS = "class";
    private static final String KEY_METHOD = "method";
    private static final String KEY_LINE = "line";
    private static final String KEY_STACK = "stack";
    private static final String KEY_TIME = "time";
    private static final String KEY_ID = "app_crash_id";
    private static final String LEGACY_ID = "legacy";
    private static final int FIELD_LIMIT = 512;
    private static final int MESSAGE_LIMIT = 2_048;
    private static final int STACK_LIMIT = 32 * 1024;
    private static final int MAX_CAUSES = 8;
    private static final int MAX_FRAMES = 80;

    private AppCrashStore() {}

    record Record(String message, String type, String file, String owner, String method,
                  int line, String stack, long time) {}

    public static synchronized void persist(Context context, Throwable throwable) {
        StackTraceElement[] frames = throwable.getStackTrace();
        StackTraceElement first = frames.length > 0 ? frames[0] : null;

        SharedPreferences.Editor editor = prefs(context).edit();
        editor.putString(KEY_ID, UUID.randomUUID().toString());
        editor.putBoolean(KEY_PENDING, true);
        editor.putString(KEY_MESSAGE, limit(throwable.getMessage(), MESSAGE_LIMIT));
        editor.putString(KEY_TYPE, limit(throwable.getClass().getName(), FIELD_LIMIT));
        editor.putString(KEY_FILE, first != null ? limit(first.getFileName(), FIELD_LIMIT) : null);
        editor.putString(KEY_CLASS, first != null ? limit(first.getClassName(), FIELD_LIMIT) : null);
        editor.putString(KEY_METHOD, first != null ? limit(first.getMethodName(), FIELD_LIMIT) : null);
        editor.putInt(KEY_LINE, first != null ? first.getLineNumber() : -1);
        editor.putString(KEY_STACK, formatStack(throwable, frames));
        editor.putLong(KEY_TIME, System.currentTimeMillis());
        editor.commit();
    }

    private static String formatStack(Throwable throwable, StackTraceElement[] frames) {
        StringBuilder out = new StringBuilder();
        Throwable cause = throwable;
        for (int depth = 0; depth < MAX_CAUSES && cause != null && out.length() < STACK_LIMIT; depth++) {
            if (depth > 0) out.append("Caused by: ");
            out.append(limit(cause.getClass().getName(), FIELD_LIMIT));
            String message = cause.getMessage();
            if (message != null) out.append(": ").append(limit(message, MESSAGE_LIMIT));
            out.append('\n');
            for (int i = 0; i < Math.min(frames.length, MAX_FRAMES) && out.length() < STACK_LIMIT; i++) {
                out.append("\tat ").append(limit(frames[i].toString(), FIELD_LIMIT)).append('\n');
            }
            if (frames.length > MAX_FRAMES) out.append("\t… more frames\n");
            Throwable next = cause.getCause();
            if (next == cause) break;
            cause = next;
            if (cause != null && depth + 1 < MAX_CAUSES && out.length() < STACK_LIMIT) {
                frames = cause.getStackTrace();
            }
        }
        return limit(out.toString(), STACK_LIMIT);
    }

    public static Intent pendingIntent(Context context) {
        Map<String, ?> values;
        try {
            values = prefs(context).getAll();
        } catch (RuntimeException unreadable) {
            return null;
        }
        if (!Boolean.TRUE.equals(values.get(KEY_PENDING))) return null;
        String id = storedId(values);
        if (id == null) return null;
        return new Intent(context, ExceptionCrashActivity.class)
            .putExtra(KEY_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    /** Acknowledge only this record, retaining a bounded slot for Activity recreation. */
    static synchronized Record readAndAcknowledge(Context context, Intent intent) {
        String id = intent.getStringExtra(KEY_ID);
        if (id == null) return null;
        SharedPreferences store;
        Map<String, ?> values;
        try {
            store = prefs(context);
            values = store.getAll();
        } catch (RuntimeException unreadable) {
            return null;
        }
        if (!id.equals(storedId(values))) return null;
        if (Boolean.TRUE.equals(values.get(KEY_PENDING))) {
            try {
                store.edit().remove(KEY_PENDING).apply();
            } catch (RuntimeException ignored) {
                // An unavailable acknowledgement must not break the recovery screen.
            }
        }
        return new Record(string(values, KEY_MESSAGE, MESSAGE_LIMIT), string(values, KEY_TYPE, FIELD_LIMIT),
            string(values, KEY_FILE, FIELD_LIMIT), string(values, KEY_CLASS, FIELD_LIMIT),
            string(values, KEY_METHOD, FIELD_LIMIT), values.get(KEY_LINE) instanceof Integer line ? line : -1,
            string(values, KEY_STACK, STACK_LIMIT), values.get(KEY_TIME) instanceof Long time ? time : System.currentTimeMillis());
    }

    private static String storedId(Map<String, ?> values) {
        if (values.get(KEY_ID) instanceof String id) return id;
        // Older APKs used this same single slot but did not assign an identifier.
        return values.containsKey(KEY_STACK) || values.containsKey(KEY_TIME) ? LEGACY_ID : null;
    }

    private static String string(Map<String, ?> values, String key, int max) {
        return values.get(key) instanceof String s ? limit(s, max) : null;
    }

    private static String limit(String value, int max) {
        return value != null && value.length() > max ? value.substring(0, max - 1) + "…" : value;
    }

    public static synchronized void clear(Context context) {
        prefs(context).edit().clear().apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
