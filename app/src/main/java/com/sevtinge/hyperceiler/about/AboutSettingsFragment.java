package com.sevtinge.hyperceiler.about;

import static com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.System.getSystemVersionIncremental;
import static com.sevtinge.hyperceiler.libhook.utils.api.PropUtils.getProp;

import android.content.Intent;
import android.os.Build;

import com.sevtinge.hyperceiler.BuildConfig;
import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.common.base.BasePreferenceFragment;
import com.sevtinge.hyperceiler.diagnostics.HookDiagnosticsActivity;
import com.sevtinge.hyperceiler.log.LogViewerActivity;
import com.sevtinge.hyperceiler.utils.AboutPhoneUtils;

public class AboutSettingsFragment extends BasePreferenceFragment {
    @Override
    public int getPreferenceScreenResId() {
        return R.xml.prefs_about;
    }

    @Override
    public void initPrefs() {
        findPreference("about_version").setSummary(BuildConfig.VERSION_NAME + " | " + BuildConfig.BUILD_TYPE);
        String model = getProp("ro.product.marketname");
        findPreference("about_model").setSummary(model.isEmpty() ? Build.MODEL : model);
        findPreference("about_android").setSummary(Build.VERSION.RELEASE);
        String osVersion = AboutPhoneUtils.addVersionSuffix(requireContext());
        if (osVersion.isEmpty()) osVersion = getSystemVersionIncremental();
        findPreference("about_os").setSummary(osVersion.isEmpty() ? Build.VERSION.RELEASE : osVersion);

        findPreference("about_diagnostics").setIntent(new Intent(requireContext(), HookDiagnosticsActivity.class));
        findPreference("about_logs").setIntent(new Intent(requireContext(), LogViewerActivity.class));
    }
}
