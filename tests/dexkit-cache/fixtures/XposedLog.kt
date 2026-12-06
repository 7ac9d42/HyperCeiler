// SPDX-License-Identifier: AGPL-3.0-or-later
@file:Suppress("UNUSED_PARAMETER")
package com.sevtinge.hyperceiler.common.log

object XposedLog {
    fun d(tag: String, message: String) = Unit
    fun w(tag: String, message: String, error: Throwable? = null) = Unit
}
