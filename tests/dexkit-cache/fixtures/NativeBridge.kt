// SPDX-License-Identifier: AGPL-3.0-or-later
@file:Suppress("UNUSED_PARAMETER")
package org.luckypray.dexkit

import java.util.concurrent.atomic.AtomicInteger

// Stand in only for native query dispatch; descriptors and reflection wrappers are from DexKit.
class DexKitBridge

object DexKitCacheBridge {
    interface Cache {
        fun getString(key: String, default: String?): String?
        fun putString(key: String, value: String)
        fun getStringList(key: String, default: List<String>?): List<String>?
        fun putStringList(key: String, value: List<String>)
        fun remove(key: String)
        fun getAllKeys(): Collection<String>
        fun clearAll()
    }

    class RecyclableBridge {
        private val raw = DexKitBridge()
        val calls = AtomicInteger()
        var closed = false
            private set

        fun withBridge(block: (DexKitBridge) -> Unit) {
            check(!closed)
            calls.incrementAndGet()
            block(raw)
        }

        fun close() { closed = true }
    }

    fun init(cache: Cache) = Unit
    fun create(tag: String, path: String) = RecyclableBridge()
    fun create(tag: String, loader: ClassLoader) = RecyclableBridge()
    fun clearAllCache(): Unit = error("Not used by this fixture")
}
