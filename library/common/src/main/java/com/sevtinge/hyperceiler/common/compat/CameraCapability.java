// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.common.compat;

/** 相机已有的设备/版本约束；不改变用户保存的开关，也不保证具体方法一定存在。 */
public enum CameraCapability {
    THEME_COLOR("camera_custom_theme_color"),
    BLACK_LEICA("camera_black_leica"),
    CLOUD_WATERMARK("camera_cloud_watermark"),
    SUPER_HIGH_QUALITY("camera_super_high_quality"),
    UNLOCK_LEICA("camera_unlock_leica");

    public static final String PACKAGE = "com.android.camera";
    public enum State { AVAILABLE, UNKNOWN_VERSION, DEVICE_UNSUPPORTED, VERSION_UNSUPPORTED, ALREADY_SUPPORTED }

    public final String preferenceKey;

    CameraCapability(String key) {
        preferenceKey = "prefs_key_" + key;
    }

    public State evaluate(long version, boolean pad) {
        // 解锁徕卡只有 Pad 限制，无版本条件。
        if (this == UNLOCK_LEICA) return pad ? State.DEVICE_UNSUPPORTED : State.AVAILABLE;
        if (version <= 0) return State.UNKNOWN_VERSION;
        // 旧页面先设置 Pad 提示，再用版本提示覆盖；两种限制都禁止执行。
        if ((this == THEME_COLOR && version > 620000000L) || (this == BLACK_LEICA && version > 630000000L)) {
            return State.ALREADY_SUPPORTED;
        }
        if ((this == CLOUD_WATERMARK && (version < 620000000L || version > 700000000L))
            || (this == SUPER_HIGH_QUALITY && version >= 630000000L && version <= 640000000L)) {
            return State.VERSION_UNSUPPORTED;
        }
        if (pad && (this == BLACK_LEICA || this == SUPER_HIGH_QUALITY)) return State.DEVICE_UNSUPPORTED;
        return State.AVAILABLE;
    }
}
