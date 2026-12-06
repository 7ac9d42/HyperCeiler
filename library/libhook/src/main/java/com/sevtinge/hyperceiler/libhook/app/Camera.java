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
package com.sevtinge.hyperceiler.libhook.app;

import static com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.Miui.isPad;

import android.content.Context;
import android.content.pm.PackageManager;

import com.hchen.database.HookBase;
import com.sevtinge.hyperceiler.common.compat.CameraCapability;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.libhook.base.BaseLoad;
import com.sevtinge.hyperceiler.libhook.rules.camera.BlackLeica;
import com.sevtinge.hyperceiler.libhook.rules.camera.CloudWatermark;
import com.sevtinge.hyperceiler.libhook.rules.camera.CustomCameraColor;
import com.sevtinge.hyperceiler.libhook.rules.camera.CustomWatermark;
import com.sevtinge.hyperceiler.libhook.rules.camera.EnableLabOptions;
import com.sevtinge.hyperceiler.libhook.rules.camera.MaxScreenBrightness;
import com.sevtinge.hyperceiler.libhook.rules.camera.Unlock4k60;
import com.sevtinge.hyperceiler.libhook.rules.camera.UnlockLeica;
import com.sevtinge.hyperceiler.libhook.rules.camera.UnlockSuperHighQuality;
import com.sevtinge.hyperceiler.libhook.rules.camera.UnlockTrackEyes;
import com.sevtinge.hyperceiler.libhook.utils.api.ContextUtils;

@HookBase(targetPackage = CameraCapability.PACKAGE)
public class Camera extends BaseLoad {

    // onPackageReady 早于宿主 Application；只查真实包版本，不读取设置页调试值。
    private static long readHostVersion() {
        Context system = ContextUtils.getContextNoError(ContextUtils.FlAG_ONLY_ANDROID);
        if (system == null) return -1L;
        try {
            return system.getPackageManager().getPackageInfo(CameraCapability.PACKAGE, 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            return -1L;
        }
    }

    private static boolean enabled(CameraCapability capability, long version, boolean pad) {
        return capability.evaluate(version, pad) == CameraCapability.State.AVAILABLE
            && PrefsBridge.getBoolean(capability.preferenceKey);
    }

    @Override
    public void onPackageLoaded() {
        long version = readHostVersion();
        boolean pad = isPad();
        // 拍照
        initHook(new CustomWatermark(), PrefsBridge.getBoolean("camera_custom_watermark"));
        initHook(new BlackLeica(), enabled(CameraCapability.BLACK_LEICA, version, pad));

        // 设置
        initHook(new EnableLabOptions(), PrefsBridge.getBoolean("camera_settings_lab_options"));
        initHook(new UnlockTrackEyes(), PrefsBridge.getBoolean("camera_settings_track_eyes"));

        initHook(new MaxScreenBrightness(), PrefsBridge.getBoolean("camera_max_brightness"));
        initHook(new CustomCameraColor(), enabled(CameraCapability.THEME_COLOR, version, pad));

        initHook(UnlockSuperHighQuality.INSTANCE, enabled(CameraCapability.SUPER_HIGH_QUALITY, version, pad));
        initHook(Unlock4k60.INSTANCE, PrefsBridge.getBoolean("camera_unlock_4k60"));
        initHook(UnlockLeica.INSTANCE, enabled(CameraCapability.UNLOCK_LEICA, version, pad));
        initHook(CloudWatermark.INSTANCE, enabled(CameraCapability.CLOUD_WATERMARK, version, pad));
    }
}
