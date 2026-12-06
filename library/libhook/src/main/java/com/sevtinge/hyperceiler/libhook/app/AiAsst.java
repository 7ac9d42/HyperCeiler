package com.sevtinge.hyperceiler.libhook.app;

import com.hchen.database.HookBase;
import com.sevtinge.hyperceiler.common.compat.AiAsstCapability;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.libhook.base.BaseLoad;
import com.sevtinge.hyperceiler.libhook.rules.aiasst.NewAiCaptions;
import com.sevtinge.hyperceiler.libhook.rules.aiasst.UnlockSplitTranslation;
import com.sevtinge.hyperceiler.libhook.utils.hookapi.tool.AppsTool;

@HookBase(targetPackage = AiAsstCapability.PACKAGE)
public class AiAsst extends BaseLoad {

    @Override
    public void onPackageLoaded() {
        initHook(NewAiCaptions.INSTANCE, PrefsBridge.getBoolean("aiasst_ai_captions"));
        initHook(UnlockSplitTranslation.INSTANCE, PrefsBridge.getBoolean(AiAsstCapability.SPLIT_TRANSLATION_KEY)
            && AiAsstCapability.supportsSplitTranslation(AppsTool.getPackageVersionCode(getTarget())));
    }
}
