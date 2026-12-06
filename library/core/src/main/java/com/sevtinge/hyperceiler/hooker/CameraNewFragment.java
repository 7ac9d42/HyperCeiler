/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.hooker;


import static com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.Miui.isPad;

import androidx.preference.Preference;

import com.sevtinge.hyperceiler.common.compat.CameraCapability;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;

public class CameraNewFragment extends DashboardFragment {

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.camera_new;
    }

    @Override
    public void initPrefs() {
        long version = getDisplayVersionOrLockReadOnly(CameraCapability.PACKAGE);
        if (version <= 0) return;
        boolean pad = isPad();
        for (CameraCapability capability : CameraCapability.values()) {
            Preference pref = findPreference(capability.preferenceKey);
            if (pref == null) continue;
            int hint = switch (capability.evaluate(version, pad)) {
                case ALREADY_SUPPORTED -> R.string.supported_app_version_func;
                case VERSION_UNSUPPORTED -> R.string.unsupported_app_version_func;
                case DEVICE_UNSUPPORTED -> R.string.unsupported_system_func;
                case UNKNOWN_VERSION, AVAILABLE -> 0;
            };
            if (hint != 0) {
                pref.setEnabled(false);
                pref.setSummary(hint);
            }
        }
    }
}
