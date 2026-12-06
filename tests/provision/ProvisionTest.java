import android.app.Activity;
import android.content.SharedPreferences;
import static fan.provision.OobeUtils.*;
import static fan.provision.OobeUtils.Page.*;

public class ProvisionTest {
    public static void main(String[] args) {
        Activity c = new Activity(); // Includes the debug extra, even on a fresh install.
        SharedPreferences old = c.getSharedPreferences("pref_oobe_state", 0);
        SharedPreferences checkbox = c.getSharedPreferences("operator_status", 0);
        SharedPreferences hook = c.createDeviceProtectedStorageContext().getSharedPreferences("hyperceiler_prefs", 0);
        old.edit().putString("com.android.provision.STATE_4", "CongratulationState").apply();
        checkbox.edit().putBoolean("cm_pick_status", true).apply();
        syncHookAvailability(c);
        assert !isDebugOobeMode(c) && !hook.getBoolean("prefs_key_allow_hook", true);
        assert currentPage(c) == NOTICE && !move(c, SETTINGS, true) && !isProvisioned(c);
        assert move(c, NOTICE, false) && currentPage(c) == NOTICE && !isProvisioned(c);
        assert !checkbox.getBoolean("cm_pick_status", false);

        assert move(c, NOTICE, true) && currentPage(c) == PERMISSIONS;
        assert !move(c, NOTICE, true) && !hook.getBoolean("prefs_key_allow_hook", true);
        assert move(c, PERMISSIONS, false) && currentPage(c) == NOTICE;
        assert !move(c, PERMISSIONS, true); // Back to notices revoked pending consent.
        assert move(c, NOTICE, true) && move(c, PERMISSIONS, true);
        assert currentPage(c) == SETTINGS && move(c, SETTINGS, false) && currentPage(c) == PERMISSIONS;
        assert move(c, PERMISSIONS, true);
        resetOobeState(c);
        assert !checkbox.getBoolean("cm_pick_status", false) && currentPage(c) == NOTICE;
        assert !move(c, SETTINGS, true); // Stale UI cannot finish after reset.

        assert move(c, NOTICE, true) && move(c, PERMISSIONS, true) && move(c, SETTINGS, true);
        assert isProvisioned(c) && hook.getBoolean("prefs_key_allow_hook", false) && isDebugOobeMode(c);
        assert !move(c, NOTICE, false) && !move(c, SETTINGS, true);
        resetOobeState(c);
        assert !isProvisioned(c) && !isDebugOobeMode(c) && !hook.getBoolean("prefs_key_allow_hook", true);
        old.edit().putBoolean("is_provisioned", true).apply(); // Completed legacy user, no checkbox or checkpoint.
        syncHookAvailability(c);
        assert isProvisioned(c) && hook.getBoolean("prefs_key_allow_hook", false);
        System.out.println("PASS: legacy state, refusal, accepted steps, back, stale completion, reset and hook mirror");
    }
}
