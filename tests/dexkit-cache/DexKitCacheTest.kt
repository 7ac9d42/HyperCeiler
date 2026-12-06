// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sevtinge.hyperceiler.libhook.utils.hookapi.dexkit

import android.content.pm.ApplicationInfo
import com.sevtinge.hyperceiler.libhook.base.PackageTarget
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.DexKitCacheBridge.RecyclableBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.ClassDataList
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private val manager = DexKitCacheManager
private val loader = checkNotNull(DexKitCacheTest::class.java.classLoader)
private const val MISSING = "Lfixture/no/SuchClass;"
private val first = First::class.java
private val second = Second::class.java
private val owner = Owner::class.java
private val constructor = ClassData::class.java.declaredConstructors.single { it.parameterCount == 11 }
    .apply { isAccessible = true }

private object DexKitCacheTest
private class First
private class Second
private class Owner {
    @JvmField val value: String = "value"
    fun current() = Unit
}

private fun Class<*>.descriptor() = "L${name.replace('.', '/')};"

private fun DexKitBridge.data(descriptor: String): ClassData = constructor.newInstance(
    this, 0, 0, null, 0, 0, descriptor, null, emptyList<Int>(), emptyList<Int>(), emptyList<Int>(),
) as ClassData

private fun DexKitBridge.data(type: Class<*>) = data(type.descriptor())

private fun field(name: String) = manager.javaClass.getDeclaredField(name).apply { isAccessible = true }
private fun currentBridge() = field("bridge").get(manager) as RecyclableBridge
private fun requiredMiss(): Nothing = error("No native query expected")

private inline fun <reified E : Throwable> failure(block: () -> Unit): E {
    val thrown = runCatching(block).exceptionOrNull()
    check(thrown is E) { "Expected ${E::class.java.name}, got $thrown" }
    return thrown
}

private fun session(root: File, classLoader: ClassLoader = loader) {
    manager.init(PackageTarget("fixture", ApplicationInfo(root.path, "fixture.apk"), classLoader), "fixture")
}

private fun newCache(root: File, classLoader: ClassLoader = loader): JsonFileCache {
    val cache = JsonFileCache(File(root, "not-a-device-cache.json"), "fixture(1)", null, "fixture")
    field("cache").set(manager, cache)
    // Skip only the once-per-process JNI library load; keep the actual init/release methods.
    field("cacheInitialized").setBoolean(manager, true)
    session(root, classLoader)
    return cache
}

private fun staleSingle(root: File) {
    val cache = newCache(root)
    cache.putString("shared", MISSING)
    cache.putStringList("shared", listOf(second.descriptor()))
    cache.putString("unrelated", owner.descriptor())
    check(manager.findMember<Class<*>>("shared") {
        check(cache.getString("shared", null) == null)
        it.data(first)
    } == first)
    check(cache.getString("shared", null) == first.descriptor())
    check(manager.findMember<Class<*>>("shared") { requiredMiss() } == first)
    check(manager.findMemberList<Class<*>>("shared") { requiredMiss() } == listOf(second))
    check(manager.findMember<Class<*>>("unrelated") { requiredMiss() } == owner)
    check(currentBridge().calls.get() == 1)
}

private fun staleList(root: File) {
    val cache = newCache(root)
    cache.putString("shared", owner.descriptor())
    cache.putStringList("shared", listOf(first.descriptor(), MISSING))
    failure<ClassNotFoundException> {
        manager.findMemberList<Class<*>>("shared") {
            check(cache.getStringList("shared", null) == null)
            ClassDataList(listOf(it.data(owner), it.data(MISSING)))
        }
    }
    check(currentBridge().calls.get() == 1)
    check(cache.getStringList("shared", null) == null)
    check(manager.findMember<Class<*>>("shared") { requiredMiss() } == owner)
    val ordered = manager.findMemberList<Class<*>>("shared") {
        ClassDataList(listOf(it.data(second), it.data(first)))
    }
    check(ordered == listOf(second, first))
    check(manager.findMemberList<Class<*>>("shared") { requiredMiss() } == ordered)
    check(manager.findMemberList<Class<*>>("empty") { ClassDataList() }.isEmpty())
    check(manager.findMemberList<Class<*>>("empty") { requiredMiss() }.isEmpty())
    check(currentBridge().calls.get() == 3)
}

private fun badDescriptors(root: File) {
    val cache = newCache(root)
    val prefix = owner.descriptor()
    val descriptors = listOf("$prefix->old()V", "$prefix->absent:Ljava/lang/String;",
        "$prefix->missingParens", "$prefix->invalid()", "$prefix->wrongType()X", "not-a-class",
        "$prefix-><init>()V")
    for (descriptor in descriptors) {
        cache.putString("broken", descriptor)
        check(manager.findMember<Class<*>>("broken") { it.data(owner) } == owner)
        check(cache.getString("broken", null) == prefix)
    }
    cache.putString("method", "$prefix->current()V")
    cache.putString("field", "$prefix->value:Ljava/lang/String;")
    check(manager.findMember<Method>("method") { requiredMiss() }.name == "current")
    check(manager.findMember<Field>("field") { requiredMiss() }.name == "value")
    check(currentBridge().calls.get() == descriptors.size)
}

private fun exceptionBoundaries(root: File) {
    val blocked = "fixture.no.SuchClass"
    var rejection: Throwable = NoClassDefFoundError("linkage must escape")
    val rejectingLoader = object : ClassLoader(loader) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name == blocked) throw rejection
            return super.loadClass(name, resolve)
        }
    }
    val cache = newCache(root, rejectingLoader)
    cache.putString("blocked", MISSING)
    check(failure<NoClassDefFoundError> { manager.findMember<Class<*>>("blocked") { requiredMiss() } } === rejection)
    rejection = SecurityException("policy must escape")
    check(failure<SecurityException> { manager.findMember<Class<*>>("blocked") { requiredMiss() } } === rejection)
    rejection = IllegalAccessError("linker error must escape")
    check(failure<IllegalAccessError> { manager.findMember<Class<*>>("blocked") { requiredMiss() } } === rejection)
    check(cache.getString("blocked", null) == MISSING)
    check(currentBridge().calls.get() == 0)

    session(root)
    val queryFailure = NoSuchMethodException("query failure")
    check(failure<RuntimeException> { manager.findMember<Class<*>>("query") { throw queryFailure } }.cause === queryFailure)
    check(failure<RuntimeException> { manager.findMemberList<Class<*>>("query") { throw queryFailure } }.cause === queryFailure)
    failure<ClassNotFoundException> { manager.findMember<Class<*>>("query") { it.data(MISSING) } }
    check(cache.getString("query", null) == null)
    check(cache.getStringList("query", null) == null)
    check(currentBridge().calls.get() == 3)
}

private fun concurrentReplacement(root: File, list: Boolean, sameDescriptor: Boolean = false) {
    val entered = CountDownLatch(1)
    val replacementPut = CountDownLatch(1)
    val className = if (sameDescriptor) first.name else "fixture.no.SuchClass"
    val stale = if (sameDescriptor) first.descriptor() else MISSING
    val gate = object : ClassLoader(loader) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name == className && entered.count > 0) {
                entered.countDown()
                check(replacementPut.await(5, TimeUnit.SECONDS))
                throw ClassNotFoundException(name)
            }
            return super.loadClass(name, resolve)
        }
    }
    val cache = newCache(root, gate)
    val key = "same"
    val valid = if (sameDescriptor) first else second
    if (list) {
        cache.putStringList(key, listOf(stale))
        cache.putString(key, owner.descriptor())
    } else {
        cache.putString(key, stale)
        cache.putStringList(key, listOf(owner.descriptor()))
    }
    val writer = thread(isDaemon = true) {
        check(entered.await(5, TimeUnit.SECONDS))
        if (list) cache.putStringList(key, listOf(valid.descriptor()))
        else cache.putString(key, valid.descriptor())
        replacementPut.countDown()
    }
    if (list) {
        check(manager.findMemberList<Class<*>>(key) { requiredMiss() } == listOf(valid))
        check(cache.getString(key, null) == owner.descriptor())
    } else {
        check(manager.findMember<Class<*>>(key) { requiredMiss() } == valid)
        check(cache.getStringList(key, null) == listOf(owner.descriptor()))
    }
    writer.join(5000)
    check(!writer.isAlive)
    check(currentBridge().calls.get() == 0)
}

private fun concurrentPublish(root: File) {
    val cache = newCache(root)
    check(manager.findMember<Class<*>>("race") {
        cache.putString("race", second.descriptor())
        it.data(first)
    } == first)
    check(manager.findMember<Class<*>>("race") { requiredMiss() } == second)
    check(manager.findMemberList<Class<*>>("race") {
        cache.putStringList("race", listOf(second.descriptor()))
        ClassDataList(listOf(it.data(first)))
    } == listOf(first))
    check(manager.findMemberList<Class<*>>("race") { requiredMiss() } == listOf(second))
    check(currentBridge().calls.get() == 2)
}

private fun sessionBoundary(root: File) {
    val cache = newCache(root)
    cache.putString("class", first.descriptor())
    val oldBridge = currentBridge()
    manager.releaseBridge()
    check(oldBridge.closed)
    check(failure<IllegalStateException> { manager.findMember<Class<*>>("class") { requiredMiss() } }.message == "DexKit not ready")
    check(failure<IllegalStateException> { manager.findMemberList<Class<*>>("class") { requiredMiss() } }.message == "DexKit not ready")
    check(failure<IllegalStateException> { manager.init(PackageTarget("android", null, loader), "system_server") }
        .message?.startsWith("DexKit requires ApplicationInfo") == true)
    val rejectingLoader = object : ClassLoader(loader) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name == first.name) throw ClassNotFoundException(name)
            return super.loadClass(name, resolve)
        }
    }
    session(root, rejectingLoader)
    check(currentBridge() !== oldBridge)
    check(field("cache").get(manager) === cache)
    check(manager.findMember<Class<*>>("class") { it.data(second) } == second)
    check(currentBridge().calls.get() == 1)
}

fun main(args: Array<String>) {
    val root = File(args.single())
    staleSingle(root)
    staleList(root)
    badDescriptors(root)
    exceptionBoundaries(root)
    concurrentReplacement(root, list = false)
    concurrentReplacement(root, list = true)
    concurrentReplacement(root, list = false, sameDescriptor = true)
    concurrentReplacement(root, list = true, sameDescriptor = true)
    concurrentPublish(root)
    sessionBoundary(root)
    println("PASS: DexKit typed stale fallback, complete publication, queue races and exception/session boundaries")
}
