/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package fan.provision;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

public final class OobeUtils {
    public static final String EXTRA_DEBUG_OOBE = "extra_debug_oobe";
    private static final String KEY_IS_PROVISIONED = "is_provisioned";
    // 只有用户在本地说明页点击「同意」后才会写入。旧状态栈/复选框不是确认。
    private static final String ACCEPTED_PAGE = "accepted_setup_page";

    public enum Page {
        NOTICE, PERMISSIONS, SETTINGS;

        public static Page restore(String checkpoint) {
            return switch (checkpoint) {
                case "PERMISSIONS" -> PERMISSIONS;
                case "SETTINGS" -> SETTINGS;
                default -> NOTICE;
            };
        }

        public Page destination(boolean forward) {
            return switch (this) {
                case NOTICE -> forward ? PERMISSIONS : null;
                case PERMISSIONS -> forward ? SETTINGS : NOTICE;
                case SETTINGS -> forward ? null : PERMISSIONS;
            };
        }
    }

    private OobeUtils() {}

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("pref_oobe_state", Context.MODE_PRIVATE);
    }

    public static boolean isProvisioned(Context context) {
        return state(context).getBoolean(KEY_IS_PROVISIONED, false);
    }

    public static boolean isDebugOobeMode(Context context) {
        return context instanceof Activity activity && activity.getIntent() != null
            && activity.getIntent().getBooleanExtra(EXTRA_DEBUG_OOBE, false) && isProvisioned(context);
    }

    public static Page currentPage(Context context) {
        return Page.restore(state(context).getString(ACCEPTED_PAGE, ""));
    }

    /** 仅接受当前页的相邻步骤。重置后，旧设置页的完成动作不会恢复授权。 */
    public static boolean move(Context context, Page from, boolean forward) {
        if (isProvisioned(context) || currentPage(context) != from) return false;
        if (from == Page.NOTICE && !forward) {
            resetOobeState(context);
            return true;
        }
        Page to = from.destination(forward);
        boolean complete = from == Page.SETTINGS && forward;
        SharedPreferences.Editor edit = state(context).edit().clear();
        if (to != null && to != Page.NOTICE) edit.putString(ACCEPTED_PAGE, to.name());
        if (complete) edit.putBoolean(KEY_IS_PROVISIONED, true);
        edit.apply();
        if (complete) syncHookAvailability(context);
        return true;
    }

    public static void resetOobeState(Context context) {
        state(context).edit().clear().apply();
        context.getSharedPreferences("operator_status", Context.MODE_PRIVATE).edit().clear().apply();
        syncHookAvailability(context);
    }

    /** Provider 启动也会同步标记；这里只写设备保护区，不启动任何界面。 */
    public static void syncHookAvailability(Context context) {
        context.createDeviceProtectedStorageContext().getSharedPreferences("hyperceiler_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("prefs_key_allow_hook", isProvisioned(context)).apply();
    }
}
