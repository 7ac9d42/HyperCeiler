/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.utils.api;

public final class DeviceHelper {
    public static final class Miui {
        public static boolean pad;
        public static Runnable duringRead = () -> {};
        public static boolean isPad() {
            duringRead.run();
            return pad;
        }
    }
}
