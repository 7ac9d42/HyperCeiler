// SPDX-License-Identifier: AGPL-3.0-or-later
@file:Suppress("UNUSED_PARAMETER")
package org.json

// The fixture exercises the real cache maps, locking and write queue, not Android disk I/O.
private fun unsupported(): Nothing = error("JSON I/O is not implemented in the host fixture")

class JSONObject() {
    constructor(text: String) : this() { unsupported() }
    fun optInt(key: String, default: Int): Int = unsupported()
    fun has(key: String): Boolean = unsupported()
    fun getString(key: String): String = unsupported()
    fun optJSONObject(key: String): JSONObject? = unsupported()
    fun keys(): Iterator<String> = unsupported()
    fun getJSONArray(key: String): JSONArray = unsupported()
    fun put(key: String, value: Any): JSONObject = unsupported()
    fun toString(indent: Int): String = unsupported()
}

class JSONArray {
    fun length(): Int = unsupported()
    fun getString(index: Int): String = unsupported()
    fun put(value: String): JSONArray = unsupported()
}
