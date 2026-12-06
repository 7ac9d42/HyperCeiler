/*
  * This file is part of HyperCeiler.

  * HyperCeiler is free software: you can redistribute it and/or modify
  * it under the terms of the GNU Affero General Public License as
  * published by the Free Software Foundation, either version 3 of the
  * License.

  * This program is distributed in the hope that it will be useful,
  * but WITHOUT ANY WARRANTY; without even the implied warranty of
  * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
  * GNU Affero General Public License for more details.

  * You should have received a copy of the GNU Affero General Public License
  * along with this program.  If not, see <https://www.gnu.org/licenses/>.

  * Copyright (C) 2023-2026 HyperCeiler Contributions
*/
package com.sevtinge.hyperceiler.libhook.rules.mms

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PersistableBundle
import android.os.SystemClock
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createAfterHook
import java.security.MessageDigest

// https://github.com/YunZiA/HyperStar/blob/master/app/src/main/java/com/yunzia/hyperstar/hook/app/mms/AutoCopyVerificationCode.kt
object AutoCopyVerificationCode : BaseHook() {
    private const val COPY_RECEIVER = "com.android.mms.transaction.VerificationCodeCopyReceiver"
    private val genericCopyCode = Regex("[A-Za-z0-9]{4,8}|[0-9]{2,4}[ -][0-9]{2,4}")
    private var lastDigest: ByteArray? = null
    private var lastCopiedAt = 0L

    override fun init() {
        val fourArgs = arrayOf(Context::class.java, Int::class.java, Intent::class.java, Int::class.java)
        for (factory in listOf("getActivity", "getBroadcast", "getService")) {
            for (types in listOf(fourArgs, arrayOf(*fourArgs, Bundle::class.java))) {
                val method = try {
                    PendingIntent::class.java.getMethod(factory, *types)
                } catch (_: NoSuchMethodException) {
                    continue // SDK 37 上部分工厂没有带 Bundle 的重载。
                }
                debugProtect("hook PendingIntent.$factory/${types.size}") {
                    method.createAfterHook { param ->
                        if (param.result !is PendingIntent) return@createAfterHook
                        val context = param.args[0] as? Context ?: return@createAfterHook
                        val intent = param.args[2] as? Intent ?: return@createAfterHook
                        try {
                            intent.verificationCode()?.let { copyIfNew(context, it) }
                        } catch (_: RuntimeException) {
                            // 畸形 extras 或不可用的剪贴板不能影响通知，也不记录携带正文的异常。
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION") // 直接检查类型，避免 Bundle 的类型警告打印输入值。
    private fun Intent.verificationCode(): String? {
        val data = extras ?: return null
        val function = data["function_type"]
        if (function != null && function != "function_copy") return null
        val codeMark = data["is_verification_code"]
        if (codeMark != null && codeMark != true) return null
        val receiver = component
        val verified = codeMark == true ||
            (receiver?.packageName == "com.android.mms" && receiver.className == COPY_RECEIVER)
        // 旧 Activity 也不能仅凭短数字认定验证码。专用标记则信任短信已提取的值。
        if (!verified && function != "function_copy") return null
        val text = (data["extra_text"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (verified) return text
        // 通用复制动作也可携带正文：这里才要求短码形状，不从句子中提取。
        return text.takeIf { genericCopyCode.matches(it) && it.any { c -> c in '0'..'9' } }
    }

    @Synchronized
    private fun copyIfNew(context: Context, text: String) {
        val now = SystemClock.elapsedRealtime()
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        if (now - lastCopiedAt < 60_000L && digest.contentEquals(lastDigest)) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(null, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean("mms_is_ververification_code", true)
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        clipboard.setPrimaryClip(clip)
        lastDigest = digest
        lastCopiedAt = now
    }
}
