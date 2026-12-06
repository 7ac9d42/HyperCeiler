// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.libhook.base

import android.content.pm.ApplicationInfo

class PackageTarget(val packageName: String, val applicationInfo: ApplicationInfo?, val classLoader: ClassLoader)
