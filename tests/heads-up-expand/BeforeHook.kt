package io.github.lingqiqi5211.ezhooktool.xposed.dsl

import java.lang.reflect.Method
import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam

fun Method.createBeforeHook(callback: (HookParam) -> Unit) = createAfterHook(callback)
