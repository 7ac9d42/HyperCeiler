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
package com.sevtinge.hyperceiler.dashboard;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.sevtinge.hyperceiler.common.log.AndroidLog;
import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.base.ActivityCallback;
import com.sevtinge.hyperceiler.hooker.framework.OtherSettings;
import com.sevtinge.hyperceiler.hooker.home.HomeDockSettings;
import com.sevtinge.hyperceiler.hooker.home.HomeFolderSettings;
import com.sevtinge.hyperceiler.hooker.home.HomeGestureSettings;
import com.sevtinge.hyperceiler.hooker.various.AlertDialogSettings;
import com.sevtinge.hyperceiler.sub.MultiActionSettings;

import fan.appcompat.app.AppCompatActivity;
import fan.preference.PreferenceFragment;

public class SubSettings extends AppCompatActivity implements ActivityCallback,
    PreferenceFragment.OnPreferenceStartFragmentCallback {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguageHelper.wrapContext(newBase));
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings_sub);
        FragmentManager fragments = getSupportFragmentManager();
        if (fragments.findFragmentById(R.id.frame_content) != null) return;

        Intent intent = getIntent();
        String name = intent.getStringExtra(":settings:show_fragment");
        if (TextUtils.isEmpty(name)) return;
        Fragment fragment;
        try {
            fragment = fragments.getFragmentFactory().instantiate(getClassLoader(), name);
        } catch (Exception e) {
            AndroidLog.e("SubSettings", "Cannot instantiate " + name, e);
            return;
        }
        Bundle args = intent.getBundleExtra(":settings:show_fragment_args");
        if (args != null) {
            args.putString(":fragment:show_title", intent.getStringExtra(":settings:show_fragment_title"));
            args.putInt(":fragment:show_title_resid", intent.getIntExtra(":settings:show_fragment_title_resid", 0));
        }
        fragment.setArguments(args);
        fragments.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.frame_content, fragment)
            .commitNow();
    }

    @Override
    public boolean onPreferenceStartFragment(@NonNull PreferenceFragmentCompat caller, @NonNull Preference pref) {
        boolean addKey = caller instanceof OtherSettings || caller instanceof HomeDockSettings ||
            caller instanceof HomeFolderSettings || caller instanceof AlertDialogSettings ||
            caller instanceof HomeGestureSettings || caller instanceof MultiActionSettings;
        onStartSubSettingsForArguments(this, pref, addKey);
        return true;
    }
}
