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

import android.app.Activity;
import android.content.Context;

import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;

import java.util.Locale;

public class LanguageHelper {
    public static void init(Context context) {
        AppLanguageHelper.init(context);
    }

    public static void setIndexLanguage(Activity activity, int index, boolean recreate) {
        AppLanguageHelper.setIndexLanguage(activity, index, recreate);
    }

    public static void clearLanguage(Context context) {
        AppLanguageHelper.clearLanguage(context);
    }

    public static Context wrapContext(Context base) {
        return AppLanguageHelper.wrapContext(base);
    }

    public static Locale getCurrentLocale(Context context) {
        return AppLanguageHelper.getCurrentLocale(context);
    }

    public static int getCurrentLanguageIndex(Context context) {
        return AppLanguageHelper.getCurrentLanguageIndex(context);
    }

    public static CharSequence[] getLanguageEntries(Context context) {
        return AppLanguageHelper.getLanguageEntries(context);
    }

    public static CharSequence[] getLanguageEntryValues() {
        return AppLanguageHelper.getLanguageEntryValues();
    }

    public static boolean hasExplicitLanguage(Context context) {
        return AppLanguageHelper.hasExplicitLanguage(context);
    }

}
