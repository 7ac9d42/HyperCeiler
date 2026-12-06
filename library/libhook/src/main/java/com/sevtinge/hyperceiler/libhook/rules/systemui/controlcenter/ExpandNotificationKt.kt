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
package com.sevtinge.hyperceiler.libhook.rules.systemui.controlcenter

import android.os.Handler
import android.os.Looper
import android.view.View
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import io.github.lingqiqi5211.ezhooktool.core.callMethodOrNull
import io.github.lingqiqi5211.ezhooktool.core.findMethodOrNull
import io.github.lingqiqi5211.ezhooktool.core.loadClass
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createAfterHook
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createBeforeHook
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getBooleanFieldOrNull
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getObjectFieldOrNull
import java.lang.ref.WeakReference
import java.util.WeakHashMap

object ExpandNotificationKt : BaseHook() {
    private const val HEADS_UP_EXPAND_DELAY_MS = 60L

    private val packages by lazy { PrefsBridge.getStringSet("system_ui_control_center_expand_notification") }

    private fun targetEntry(row: Any): Any? {
        if (row.getBooleanFieldOrNull("mOnKeyguard") != false) return null
        val entry = row.getObjectFieldOrNull("mEntry") ?: row.callMethodOrNull("getEntry") ?: return null
        val sbn = entry.getObjectFieldOrNull("mSbn") ?: return null
        val pkg = sbn.callMethodOrNull("getPackageName") as? String ?: return null
        return entry.takeIf { pkg in packages }
    }

    override fun init() {
        val rowClass = loadClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow")
        rowClass.findMethodOrNull { name("setFeedbackIcon") }?.createBeforeHook {
            if (targetEntry(it.thisObject) != null) it.thisObject.callMethodOrNull("setSystemExpanded", true)
        }

        val headsUp = rowClass.findMethodOrNull {
            name("setHeadsUp"); params(Boolean::class.java); voidReturnType(); notStatic()
        } ?: return
        val toggle = rowClass.findMethodOrNull {
            name("toggleExpansionState"); params(View::class.java, Boolean::class.java); voidReturnType(); notStatic()
        } ?: return
        val clicks = HeadsUpClicks()
        registerHotReloadCleanup { clicks.dispose() }
        // pinned 的点击直接翻转 mExpandedWhenPinned，不会设置 mHasUserChangedExpansion。
        toggle.createBeforeHook { (it.thisObject as? View)?.let(clicks::onToggle) }
        headsUp.createAfterHook {
            val row = it.thisObject as? View ?: return@createAfterHook
            clicks.onHeadsUp(row, it.args[0] == true)
        }
    }

    private class HeadsUpClicks {
        private class Episode(entry: Any) {
            val entry = WeakReference(entry)
            var task: Runnable? = null
        }

        private val handler = Handler(Looper.getMainLooper())
        private val episodes = WeakHashMap<View, Episode>()
        private var disposed = false

        @Synchronized fun onHeadsUp(row: View, shown: Boolean) {
            if (disposed) return
            val entry = if (shown && row.isAttachedToWindow) targetEntry(row) else null
            val old = episodes[row]
            if (entry != null && old?.entry?.get() === entry) return
            episodes.remove(row)?.task?.let(handler::removeCallbacks)
            if (entry == null) return
            val attach = row.callMethodOrNull("getWindowAttachCount") as? Int ?: return
            val episode = Episode(entry)
            episodes[row] = episode
            val task = Runnable { runIfCurrent(row, episode, attach) }
            episode.task = task
            if (!handler.postDelayed(task, HEADS_UP_EXPAND_DELAY_MS)) episodes.remove(row)
        }

        @Synchronized fun onToggle(row: View) {
            val episode = episodes[row] ?: return
            episode.task?.let(handler::removeCallbacks)
            episode.task = null
        }

        @Synchronized private fun runIfCurrent(row: View, episode: Episode, attach: Int) {
            if (episodes[row] !== episode || episode.task == null) return
            episode.task = null // 同一次悬浮只尝试一次；进宿主 listener 前先消耗机会。
            val entry = episode.entry.get() ?: return
            if (!row.isAttachedToWindow || row.callMethodOrNull("getWindowAttachCount") != attach ||
                targetEntry(row) !== entry || row.callMethodOrNull("isHeadsUp") != true ||
                row.callMethodOrNull("isPinned") != true || row.callMethodOrNull("isExpandable") != true ||
                row.getBooleanFieldOrNull("mExpandedWhenPinned") != false ||
                row.getBooleanFieldOrNull("mHasUserChangedExpansion") != false ||
                row.getBooleanFieldOrNull("mIsSummaryWithChildren") != false
            ) return
            val listener = row.getObjectFieldOrNull("mExpandClickListener") as? View.OnClickListener ?: return
            try {
                listener.onClick(row)
            } catch (_: RuntimeException) {
                // 宿主可能已撤掉 listener 内部的依赖；不重试这个 toggle。
            }
        }

        @Synchronized fun dispose() {
            disposed = true
            episodes.clear()
            handler.removeCallbacksAndMessages(null)
        }
    }
}
