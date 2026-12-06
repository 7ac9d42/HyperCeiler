package com.sevtinge.hyperceiler.libhook.rules.systemui.statusbar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.SurfaceControl;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.sevtinge.hyperceiler.common.log.XposedLog;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;

import java.util.ArrayList;

/**
 * 截屏隐藏状态栏规则的宿主机回归测试（见 README.md）。
 *
 * <p>规则本体与 stubs 一起编译，不需要设备：stub 负责记录 receiver 并模拟
 * {@code MiuiPhoneStatusBarView#onAttachedToWindow} 的后置回调，测试再手工投递
 * {@code miui.intent.TAKE_SCREENSHOT} 广播。</p>
 */
public final class HideStatusBarScreenshotRuleTest {

    private static final Context HOST_CONTEXT = new Context();
    private static final String ACTION_TAKE_SCREENSHOT = "miui.intent.TAKE_SCREENSHOT";
    private static final String EXTRA_IS_FINISHED = "IsFinished";
    private static final String OS4_TARGET_CLASS =
        "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView";
    private static final String OS4_TARGET_METHOD = "onAttachedToWindow";

    public static void main(String[] args) {
        restoresAfterSingleRegistration();
        duplicateRegistrationOfSameViewKeepsOneReceiver();
        staleReceiverAfterHotReloadDoesNotReHide();
        recreatedStatusBarViewIsRestoredToo();
        repeatedStartBroadcastsKeepOriginalVisibility();
        strayFinishedKeepsForeignHiddenStatusBar();
        alreadyHiddenStatusBarStaysHidden();
        recreatedWindowSurfaceDoesNotStayHidden();
        System.out.println("Hide status bar on screenshot: SDK 37 attach, duplicate registration, hot reload, "
            + "view/Surface recreation, repeated start, stray finish and already hidden cases passed");
    }

    /** 只注册一次时：开始隐藏、结束恢复。 */
    private static void restoresAfterSingleRegistration() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        String target = OS4_TARGET_CLASS + "#" + OS4_TARGET_METHOD;
        check(BaseHook.hookTargets.size() == 1 && target.equals(BaseHook.hookTargets.get(0)),
            "SDK 37 只应 hook " + target);
        check(ContextCompat.registered.size() == 1, "应只注册一个 receiver");
        check(alphaOf(statusBar) == 1.0f, "初始窗口 alpha 应为 1");

        broadcast(false);
        check(statusBar.getVisibility() == View.INVISIBLE, "开始截屏应隐藏状态栏");
        check(alphaOf(statusBar) == 0.0f, "隐藏时应把窗口 alpha 置 0");
        check(XposedLog.contains("HOOK_STATE=HIDE"), "应记录 HIDE 日志");

        broadcast(true);
        check(statusBar.getVisibility() == View.VISIBLE, "结束截屏应恢复状态栏");
        check(alphaOf(statusBar) == 1.0f, "恢复时应把窗口 alpha 置回 1");
        check(XposedLog.lastCallback(true).contains("visibility=0"),
            "结束回调日志里的可见性应为 0");
    }

    /** 上游重复 initHook 时，同一个 view 只应注册一个 receiver。 */
    private static void duplicateRegistrationOfSameViewKeepsOneReceiver() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        check(BaseHook.installedHooks.size() == 2, "两次注册都会各自挂上 hook");
        check(ContextCompat.registered.size() == 1, "同一个 view 只注册一个 receiver");
        check(XposedLog.contains("HOOK_STATE=SKIP_DUPLICATE_VIEW"), "重复注册应被记录");

        broadcast(false);
        check(statusBar.getVisibility() == View.INVISIBLE, "重复注册后仍能隐藏");
        broadcast(true);
        check(statusBar.getVisibility() == View.VISIBLE, "重复注册后仍能恢复");
    }

    /**
     * 旧 receiver 仍活着时又有新的 receiver 盯上同一个 view（热重载最贴近真机的场景）：
     * 两个 receiver 都会处理同一个广播，收尾只能有一个“恢复值”生效。旧实现里后注册的一方
     * 会把 INVISIBLE 当成恢复值，把状态栏重新盖上；现在必须只恢复一次。
     */
    private static void staleReceiverAfterHotReloadDoesNotReHide() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        BaseHook.runHotReloadCleanups();
        install(new HideStatusBarBeforeScreenshot(), statusBar);
        check(ContextCompat.registered.size() == 2, "宿主侧旧 receiver 未注销，新实例会再注册一个");

        broadcast(false);
        check(statusBar.getVisibility() == View.INVISIBLE, "两个 receiver 都收到开始广播");
        broadcast(true);
        check(statusBar.getVisibility() == View.VISIBLE,
            "收尾后状态栏必须可见（旧实现在这里会留在 INVISIBLE）");
        check(alphaOf(statusBar) == 1.0f, "窗口 alpha 也要恢复");
    }

    /** 状态栏 view 被重建后，新旧 view 都应在收尾时恢复。 */
    private static void recreatedStatusBarViewIsRestoredToo() {
        reset();
        View oldStatusBar = new View(HOST_CONTEXT);
        View newStatusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), oldStatusBar);
        install(new HideStatusBarBeforeScreenshot(), newStatusBar);
        check(ContextCompat.registered.size() == 2, "两个 view 各注册一个 receiver");

        broadcast(false);
        check(oldStatusBar.getVisibility() == View.INVISIBLE
                && newStatusBar.getVisibility() == View.INVISIBLE,
            "两个 view 都应被隐藏");

        broadcast(true);
        check(oldStatusBar.getVisibility() == View.VISIBLE
                && newStatusBar.getVisibility() == View.VISIBLE,
            "两个 view 都应被恢复");
    }

    /** 同一次截屏里重复收到开始广播，不会把 INVISIBLE 记成恢复值。 */
    private static void repeatedStartBroadcastsKeepOriginalVisibility() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        broadcast(false);
        broadcast(false);
        broadcast(false);
        check(statusBar.getVisibility() == View.INVISIBLE, "重复开始广播应保持隐藏");

        broadcast(true);
        check(statusBar.getVisibility() == View.VISIBLE, "收尾后应恢复为可见");
    }

    /** 没有开始广播的结束广播不应把状态栏强行显示出来。 */
    private static void strayFinishedKeepsForeignHiddenStatusBar() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        statusBar.setVisibility(View.INVISIBLE);
        broadcast(true);
        check(statusBar.getVisibility() == View.INVISIBLE, "只应恢复本规则隐藏过的 view");
    }

    /** 隐藏前就已不可见时，恢复值应是当时的状态而不是 VISIBLE。 */
    private static void alreadyHiddenStatusBarStaysHidden() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        statusBar.setVisibility(View.INVISIBLE);
        broadcast(false);
        broadcast(true);
        check(statusBar.getVisibility() == View.INVISIBLE, "应恢复成隐藏前的 INVISIBLE");
    }

    /** 截屏期间窗口 Surface 被重建时，收尾不能留下 0 alpha。 */
    private static void recreatedWindowSurfaceDoesNotStayHidden() {
        reset();
        View statusBar = new View(HOST_CONTEXT);
        install(new HideStatusBarBeforeScreenshot(), statusBar);

        broadcast(false);
        SurfaceControl hiddenSurface = statusBar.getViewRootImpl().getSurfaceControl();
        check(alphaOf(statusBar) == 0.0f, "隐藏时应把窗口 alpha 置 0");

        hiddenSurface.invalidateForTest();
        broadcast(true);
        check(statusBar.getVisibility() == View.VISIBLE, "窗口 Surface 重建后仍要恢复可见");
        check(alphaOf(statusBar) == 1.0f, "重建后的窗口 alpha 也要为 1");
    }

    private static void install(BaseHook rule, View statusBar) {
        rule.init();
        BaseHook.driveHooks(statusBar);
    }

    private static void broadcast(boolean finished) {
        Intent intent = new Intent(ACTION_TAKE_SCREENSHOT);
        intent.putExtra(EXTRA_IS_FINISHED, finished);
        for (BroadcastReceiver receiver : new ArrayList<>(ContextCompat.registered)) {
            receiver.onReceive(HOST_CONTEXT, intent);
        }
    }

    private static float alphaOf(View statusBar) {
        SurfaceControl surface = statusBar.getViewRootImpl().getSurfaceControl();
        return surface.getAlpha();
    }

    private static void reset() {
        // 借用一次 init() 注册的热重载清理，确保上一用例遗留的隐藏状态与 view 注册都被清空。
        new HideStatusBarBeforeScreenshot().init();
        BaseHook.runHotReloadCleanups();
        BaseHook.hookTargets.clear();
        BaseHook.installedHooks.clear();
        ContextCompat.registered.clear();
        XposedLog.messages.clear();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

}
