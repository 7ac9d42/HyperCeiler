package com.android.systemui.statusbar.notification.row

import android.os.Handler.Companion.queue
import android.view.View
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import com.sevtinge.hyperceiler.libhook.rules.systemui.controlcenter.ExpandNotificationKt
import io.github.lingqiqi5211.ezhooktool.core.EzReflect
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.RegisteredHooks

data class Sbn(val packageName: String)
data class Entry(@JvmField val mSbn: Sbn = Sbn("target"))
class ExpandableNotificationRow : View() {
    @JvmField var mEntry = Entry()
    @JvmField var mExpandedWhenPinned: Boolean? = false
    @JvmField var mOnKeyguard = false
    @JvmField var mHasUserChangedExpansion = false
    @JvmField var mIsSummaryWithChildren = false
    var isPinned = true
    var isExpandable = true
    var isHeadsUp = false
        private set
    var shadeExpansions = 0
    var clicks = 0
    @JvmField var mExpandClickListener = OnClickListener { v -> toggleExpansionState(v, true) }

    fun setSystemExpanded(expanded: Boolean) { check(expanded); shadeExpansions++ }
    fun setFeedbackIcon(icon: Any?) = RegisteredHooks.invoke("setFeedbackIcon", 1, this, icon)
    fun setHeadsUp(shown: Boolean) { isHeadsUp = shown; RegisteredHooks.invoke("setHeadsUp", 1, this, shown) }
    private fun toggleExpansionState(v: View, log: Boolean) {
        RegisteredHooks.invoke("toggleExpansionState", 2, this, v, log)
        clicks++; mExpandedWhenPinned = mExpandedWhenPinned != true
    }
}

fun main() {
    EzReflect.init(ExpandableNotificationRow::class.java.classLoader)
    ExpandNotificationKt.init()
    val row = ExpandableNotificationRow()
    row.setFeedbackIcon(null); row.mOnKeyguard = true; row.setFeedbackIcon(null)
    row.mOnKeyguard = false; row.mEntry = Entry(Sbn("other")); row.setFeedbackIcon(null); row.setHeadsUp(true)
    check(row.shadeExpansions == 1 && queue.isEmpty())
    row.mEntry = Entry(); row.setHeadsUp(true); val first = queue.single(); row.setHeadsUp(true)
    check(queue.single() === first); queue.removeFirst().run(); check(row.clicks == 1)
    row.mExpandClickListener.onClick(row); row.setHeadsUp(true); check(queue.isEmpty() && row.clicks == 2)

    fun start() { row.setHeadsUp(false); row.setHeadsUp(true); check(queue.size == 1) }
    start(); val stale = queue.single(); row.mEntry = Entry(); row.setHeadsUp(true)
    check(stale !== queue.single()); stale.run(); check(row.clicks == 2)
    queue.removeFirst().run(); check(row.clicks == 3); row.mExpandedWhenPinned = false
    fun skipped(change: () -> Unit, restore: () -> Unit = {}) {
        val n = row.clicks; start(); change(); queue.removeFirst().run(); check(row.clicks == n); restore()
    }
    skipped({ row.mEntry = row.mEntry.copy() }) // same package/key, distinct binding, no new callback
    skipped({ row.mOnKeyguard = true }, { row.mOnKeyguard = false })
    skipped({ row.isAttachedToWindow = false }, { row.isAttachedToWindow = true })
    skipped({ row.attaches++ }) // detached and reattached to the same window
    skipped({ row.isPinned = false }, { row.isPinned = true })
    skipped({ row.isExpandable = false }, { row.isExpandable = true })
    skipped({ row.mExpandedWhenPinned = true }, { row.mExpandedWhenPinned = false })
    skipped({ row.mExpandedWhenPinned = null }, { row.mExpandedWhenPinned = false })
    skipped({ row.mHasUserChangedExpansion = true }, { row.mHasUserChangedExpansion = false })
    skipped({ row.mIsSummaryWithChildren = true }, { row.mIsSummaryWithChildren = false })
    val listener = row.mExpandClickListener
    skipped({ row.mExpandClickListener = View.OnClickListener { error("missing host dependency") } }, { row.mExpandClickListener = listener })
    start(); val hidden = queue.single(); row.setHeadsUp(false); check(queue.isEmpty()); hidden.run()
    start(); val touched = queue.single(); repeat(2) { row.mExpandClickListener.onClick(row) }; row.setHeadsUp(true)
    check(queue.isEmpty()); touched.run(); check(row.clicks == 5 && row.mExpandedWhenPinned == false)
    start(); val oldGeneration = queue.single(); BaseHook.cleanup(); check(queue.isEmpty())
    oldGeneration.run(); row.setHeadsUp(true); check(queue.isEmpty() && row.clicks == 5)
    ExpandNotificationKt.init(); row.setHeadsUp(true); queue.removeFirst().run(); check(row.clicks == 6)
    println("PASS shade and package gates, one-shot binding, stale callbacks, user expansion/collapse, lock, attach generation, unknown state, cleanup and reload")
}
