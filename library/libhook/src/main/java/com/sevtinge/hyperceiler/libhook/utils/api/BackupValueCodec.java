/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.utils.api;

import java.util.Arrays;
import java.util.LinkedHashSet;

/** Type information JSON scalars alone cannot preserve across a preferences round trip. */
final class BackupValueCodec {
    private BackupValueCodec() {}

    static String typeHint(Object value) {
        if (value instanceof Long) return "long";
        if (value instanceof Float f) return Float.compare(f, -0.0f) == 0 ? "float:-0" : "float";
        if (value instanceof String s && isBracketed(s)) return "string";
        return null;
    }

    static Object decodeScalar(Object value, String hint) {
        if (value instanceof String s) {
            if ("string".equals(hint) || !isBracketed(s)) return s;
            // Old files used Set.toString(); a whole bracketed literal is indistinguishable.
            String items = s.substring(1, s.length() - 1);
            return items.isEmpty() ? new LinkedHashSet<String>()
                : new LinkedHashSet<>(Arrays.asList(items.split(", ?", -1)));
        }
        if (value instanceof Number n) {
            if ("float:-0".equals(hint) && n.doubleValue() == 0) return -0.0f;
            if ("float".equals(hint) || n instanceof Double) {
                float f = n.floatValue();
                return Float.isFinite(f) ? f : null;
            }
            if ("long".equals(hint) && (n instanceof Integer || n instanceof Long)) return n.longValue();
            if (n instanceof Integer || n instanceof Long) return n;
        }
        return value instanceof Boolean ? value : null;
    }

    private static boolean isBracketed(String s) {
        return s.startsWith("[") && s.endsWith("]");
    }
}
