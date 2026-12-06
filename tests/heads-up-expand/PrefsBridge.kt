package com.sevtinge.hyperceiler.common.utils

object PrefsBridge {
    fun getStringSet(key: String) = setOf("target").also { check(key == "system_ui_control_center_expand_notification") }
}
