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
package com.sevtinge.hyperceiler.utils;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

public final class SettingLauncherHelper {

    private SettingLauncherHelper() {}

    public static void onStartSettingsForArguments(Context context, Class<?> cls, String fragment, int titleResId) {
        onStartSettingsForArguments(context, cls, fragment, null, titleResId);
    }

    public static void onStartSettingsForArguments(Context context, Class<?> cls, String fragment, Bundle args, String title) {
        onStartSettings(context, cls, fragment, null, args, 0, title);
    }

    public static void onStartSettingsForArguments(Context context, Class<?> cls, String fragment, Bundle args, int titleResId) {
        onStartSettings(context, cls, fragment, null, args, titleResId, null);
    }

    public static void onStartSettings(Context context, Class<?> cls, String fragment, Bundle extras, Bundle args, int titleResId, String title) {
        if (TextUtils.isEmpty(fragment)) throw new IllegalArgumentException("Destination fragment must be set");
        Intent intent = new Intent(Intent.ACTION_MAIN).setClass(context, cls);
        if (extras != null) intent.putExtras(extras);
        intent.putExtra(":settings:show_fragment", fragment);
        intent.putExtra(":settings:show_fragment_args", args != null ? args : new Bundle());
        intent.putExtra(":settings:show_fragment_title", title);
        intent.putExtra(":settings:show_fragment_title_resid", titleResId);
        context.startActivity(intent);
    }
}
