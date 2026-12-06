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
package com.sevtinge.hyperceiler.dashboard.base;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.preference.Preference;

import com.sevtinge.hyperceiler.dashboard.SubSettings;
import com.sevtinge.hyperceiler.prefs.XmlPreference;
import com.sevtinge.hyperceiler.utils.SettingLauncherHelper;

public interface ActivityCallback {

    default void onStartSubSettingsForArguments(Context context, Preference preference, boolean isAddPreferenceKey) {
        onStartSettingsForArguments(context, SubSettings.class, preference, isAddPreferenceKey);
    }

    default void onStartSettingsForArguments(Context context, Class<?> cls, Preference preference, boolean isAddPreferenceKey) {
        Bundle args = null;

        if (isAddPreferenceKey) {
            args = new Bundle();
            args.putString("key", preference.getKey());
        }

        if (preference instanceof XmlPreference xmlPreference) {
            if (args == null) args = new Bundle();
            args.putInt(":settings:fragment_resId", xmlPreference.getInflatedXml());
        } else {
            Intent intent = preference.getIntent();
            if (intent != null) {
                Bundle bundle = intent.getExtras();
                if (bundle != null) {
                    String xmlPath = (String) bundle.get("inflatedXml");
                    if (!TextUtils.isEmpty(xmlPath)) {
                        if (args == null) args = new Bundle();
                        String[] split = xmlPath.split("\\/");

                        String[] split2 = split[2].split("\\.");
                        if (split.length == 3) {
                            args.putInt(":settings:fragment_resId", context.getResources().getIdentifier(split2[0], split[1], context.getPackageName()));
                        }
                    }
                }
            }
        }

        String mFragmentName = preference.getFragment();
        String mTitle = preference.getTitle().toString();
        SettingLauncherHelper.onStartSettingsForArguments(context, cls, mFragmentName, args, mTitle);
    }
}
