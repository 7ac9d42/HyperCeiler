/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.utils.api;

import java.util.Objects;
import java.util.Set;

public class BackupValueCodecTest {
    static void check(Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) throw new AssertionError(actual + " != " + expected);
    }

    static void roundTrip(Object original, Object jsonScalar) {
        check(BackupValueCodec.decodeScalar(jsonScalar, BackupValueCodec.typeHint(original)), original);
    }

    public static void main(String[] args) {
        roundTrip(true, true);
        roundTrip(2, 2);
        roundTrip(2L, 2); // small JSON integers parse as Integer
        roundTrip(Long.MAX_VALUE, Long.MAX_VALUE);
        roundTrip(2f, 2); // integral JSON floats may also parse as Integer
        roundTrip(-0.0f, 0);
        roundTrip(1.25f, 1.25d);
        roundTrip("[a, b]", "[a, b]");
        roundTrip("[]", "[]");
        roundTrip("title [item] suffix", "title [item] suffix");
        check(BackupValueCodec.decodeScalar("[a, b]", null), Set.of("a", "b"));
        check(BackupValueCodec.decodeScalar("[]", null), Set.of());
        check(BackupValueCodec.decodeScalar(1.25d, null), 1.25f);
        check(BackupValueCodec.decodeScalar(Double.MAX_VALUE, null), null);
        check(BackupValueCodec.decodeScalar(new Object(), null), null);
    }
}
