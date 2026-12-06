package com.sevtinge.hyperceiler.hooker;

import androidx.preference.SwitchPreference;

import com.sevtinge.hyperceiler.common.compat.AiAsstCapability;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;

public class AiasstFragment extends DashboardFragment {

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.aiasst;
    }

    @Override
    public void initPrefs() {
        long version = getDisplayVersionOrLockReadOnly(AiAsstCapability.PACKAGE);
        if (version <= 0 || AiAsstCapability.supportsSplitTranslation(version)) return;

        SwitchPreference splitTranslation = findPreference("prefs_key_" + AiAsstCapability.SPLIT_TRANSLATION_KEY);
        if (splitTranslation != null) {
            splitTranslation.setEnabled(false);
            splitTranslation.setSummary(R.string.unsupported_app_version_func);
        }
    }
}
