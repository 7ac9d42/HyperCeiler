// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.common.compat;

/** 分屏翻译版本条件；界面可预览，注册仅以宿主真实版本为准。 */
public final class AiAsstCapability {
    public static final String PACKAGE = "com.xiaomi.aiasst.vision";
    public static final String SPLIT_TRANSLATION_KEY = "aiasst_unlock_split_screen_translation";

    private AiAsstCapability() {}

    public static boolean supportsSplitTranslation(long version) {
        return version > 0 && version <= 540110140L;
    }
}
