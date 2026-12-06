package com.sevtinge.hyperceiler.libhook.base

abstract class BaseHook {
    abstract fun init()
    companion object {
        lateinit var cleanup: () -> Unit
        fun registerHotReloadCleanup(callback: () -> Unit) { cleanup = callback }
    }
}
