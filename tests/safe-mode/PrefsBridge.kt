package com.sevtinge.hyperceiler.common.utils

object PrefsBridge {
    val values = mutableMapOf<String, Boolean>()
    fun getBoolean(key: String) = values[key] ?: false
    fun putBoolean(key: String, value: Boolean) { values[key] = value }
    fun removeByApp(key: String) { values.remove(key) }
}
