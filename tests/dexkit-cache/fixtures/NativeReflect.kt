// SPDX-License-Identifier: AGPL-3.0-or-later
@file:Suppress("UNUSED_PARAMETER")
package org.luckypray.dexkit.util

import java.lang.reflect.Field
import java.lang.reflect.Member

// DexKit has already tried JVM reflection and calls JNI as the final lookup.
// The intentionally missing members are not provided by a native fallback either.
object NativeReflect {
    @JvmStatic
    fun getReflectedField(owner: Class<*>, name: String, signature: String, isStatic: Boolean?): Field? = null

    @JvmStatic
    fun getReflectedMethod(owner: Class<*>, name: String, signature: String, isStatic: Boolean?): Member? = null
}
