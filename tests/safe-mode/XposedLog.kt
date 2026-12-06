package com.sevtinge.hyperceiler.common.log

object XposedLog {
    fun d(tag: String, message: String) = Unit
    fun w(tag: String, message: String) = Unit
    fun e(tag: String, message: String, error: Throwable) = Unit
}
