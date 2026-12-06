// SPDX-License-Identifier: AGPL-3.0-or-later
import com.sevtinge.hyperceiler.libhook.base.DataBase;
import com.sevtinge.hyperceiler.libhook.base.ModuleMatcher;
import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper;

public class RegistryMatchTest {
    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var entries = DataBase.get();
        String phase = args[0];
        var phone = entries.get("fixture.Phone");
        var pad = entries.get("fixture.Pad");
        check(phone != null && pad != null, "permanent Home entries missing");
        var matcher = new ModuleMatcher(ModuleMatcher.MatchContext.builder().exactMatch(true).build());
        check(matcher.shouldLoad(phone, "com.miui.home") && !matcher.shouldLoad(pad, "com.miui.home"), "phone matching changed");
        DeviceHelper.pad = true;
        check(!matcher.shouldLoad(phone, "com.miui.home") && matcher.shouldLoad(pad, "com.miui.home"), "pad matching changed");
        check(!matcher.shouldLoad(pad, "com.miui.home.other"), "package matching is no longer exact");

        var extra = entries.get("fixture.Extra");
        switch (phase) {
            case "initial", "deleted" -> check(extra == null && entries.size() == 2, "unexpected old registry entry");
            case "added" -> check(extra != null && entries.size() == 3 && matcher.shouldLoad(extra, "com.miui.calendar"), "new registry entry missing");
            case "modified" -> check(extra != null && entries.size() == 3 && matcher.shouldLoad(extra, "com.miui.weather2")
                && !matcher.shouldLoad(extra, "com.miui.calendar") && extra.deviceType == 1 && extra.minSdk == 37,
                "modified matching data or old package survived");
            default -> throw new AssertionError(phase);
        }
    }
}
