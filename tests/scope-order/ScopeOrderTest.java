// SPDX-License-Identifier: AGPL-3.0-or-later
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.widget.Toast;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.home.Header;
import com.sevtinge.hyperceiler.home.order.CustomOrderManager;
import com.sevtinge.hyperceiler.home.order.CustomOrderFragment;
import com.sevtinge.hyperceiler.home.order.OnCompleteCallBack;
import com.sevtinge.hyperceiler.home.utils.HeaderManager;
import com.sevtinge.hyperceiler.utils.ScopeManager;
import com.sevtinge.hyperceiler.utils.ThreadUtils;
import fan.bottomsheet.BottomSheetModal;
import io.github.libxposed.service.XposedService;
import java.util.*;

public class ScopeOrderTest {
    private static final String A = "app.alpha", B = "app.beta", C = "app.gamma";
    private static final String EXTERNAL = "app.outside", LOCAL = "people";
    private static final String NORMAL = HeaderManager.PREF_REMOVE_LIST;
    private static final String SCOPED = HeaderManager.PREF_REMOVE_LIST_SCOPE_SYNC;

    private static final class Service extends XposedService {
        final Set<String> actual = new LinkedHashSet<>();
        List<String> added;
        List<String> removed;
        OnScopeEventListener request;
        boolean readFails;
        boolean nullScope;
        Runnable onRead = () -> {};
        int reads;

        Service(String... initial) { actual.addAll(List.of(initial)); }

        @Override public List<String> getScope() {
            ++reads;
            onRead.run();
            if (readFails) throw new IllegalStateException("disconnected");
            return nullScope ? null : List.copyOf(actual);
        }
        @Override public void removeScope(List<String> packages) {
            removed = List.copyOf(packages);
            actual.removeAll(packages);
        }
        @Override public void requestScope(List<String> packages, OnScopeEventListener listener) {
            added = List.copyOf(packages);
            request = listener;
        }
        void approve(String... packages) {
            actual.addAll(List.of(packages));
            request.onScopeRequestApproved(List.of(packages));
        }
    }

    private static final class Dialog implements OnCompleteCallBack {
        final CustomOrderFragment fragment = new CustomOrderFragment();
        int refreshes;

        Dialog() {
            List<Header> data = new ArrayList<>();
            for (String pkg : List.of(A, B, C, LOCAL)) {
                Header header = new Header();
                header.summary = pkg;
                data.add(header);
            }
            CustomOrderManager.setCustomOrderList(data);
            fragment.setBottomSheetModal(new BottomSheetModal());
            fragment.setCompleteCallBack(this);
            fragment.view = fragment.onCreateView(new LayoutInflater(), null, null);
        }

        Dialog(String... target) {
            this();
            select(target);
        }

        void select(String... target) {
            List<String> chosen = List.of(target);
            for (Header row : fragment.adapter.getData()) row.displayStatus = chosen.contains(row.summary);
        }

        void confirm() { fragment.onCompleteButtonClick(); drain(); }
        boolean selected(String pkg) {
            return fragment.adapter.getData().stream().anyMatch(h -> h.summary.equals(pkg) && h.displayStatus);
        }
        @Override public void refresh() { ++refreshes; }
        @Override public void onDismiss() {}
    }

    public static void main(String[] args) {
        untouchedDraftAfterUnknownOpen();
        rebindDuringInitialReadUsesSavedDraft();
        sameBindingExternalChangesSurviveUserEdit();
        canceledWithUnknownTruthKeepsLastGood();
        cancellationWithKnownEmptyStoresActual();
        partialSuccessReconcilesOnlyActual();
        unavailableInitialReadDoesNotGuess();
        reportedApprovalCannotOverrideServiceState();
        disconnectBeforeRequestDoesNotSendToOldService();
        disconnectReleasesDialogAndRejectsOldReply();
        sameServiceRebindInvalidatesQueuedSnapshot();
        ordinaryAndNoChangePaths();
        System.out.println("Scope-order: cancellation, partial, unknown, reconnection and ordinary saves passed");
    }

    private static void untouchedDraftAfterUnknownOpen() {
        for (boolean unbound : new boolean[]{false, true}) {
            Service s = new Service(A, B, EXTERNAL);
            s.nullScope = true;
            reset(unbound ? null : s);
            Dialog d = new Dialog();
            assert d.selected(A) && !d.selected(B) : "unknown must display saved choices, not known empty";
            s.nullScope = false;
            if (unbound) ScopeManager.setService(s);
            d.confirm();
            assert s.added == null && s.removed == null : "untouched draft changed recovered scope";
            assertPrefSavedAndDismissed(d, Set.of(C));
        }
    }

    private static void rebindDuringInitialReadUsesSavedDraft() {
        Service s = new Service(B);
        reset(s);
        s.onRead = () -> ScopeManager.setService(s);
        Dialog d = new Dialog();
        assert d.selected(A) && !d.selected(B) : "stale initial read should use saved draft";
        s.onRead = () -> {};
        d.select(A, C, LOCAL);
        d.confirm();
        assert s.removed == null && List.of(C).equals(s.added) : "only explicitly edited C may be requested";
        s.approve(C);
        drain();
        assertPrefSavedAndDismissed(d, Set.of(A));
    }

    private static void sameBindingExternalChangesSurviveUserEdit() {
        Service s = new Service(A);
        reset(s);
        Dialog d = new Dialog(A, C); // Only add C and hide the local-only entry.
        s.actual.remove(A);
        s.actual.add(B);
        d.confirm();
        assert s.removed == null && List.of(C).equals(s.added) : "rewrote untouched external changes";
        s.approve(C);
        drain();
        assert s.actual.equals(Set.of(B, C));
        assertPrefSavedAndDismissed(d, Set.of(A, LOCAL));
    }

    private static void canceledWithUnknownTruthKeepsLastGood() {
        Service s = new Service(A, EXTERNAL);
        reset(s);
        Dialog d = new Dialog(A, B);
        d.confirm();
        assert s.added.equals(List.of(B));
        s.readFails = true;
        s.request.onScopeRequestFailed("user canceled");
        drain();
        assert PrefsBridge.writes == 0 : "canceled request persisted its unverified target";
        assert PrefsBridge.sets.get(SCOPED).equals(Set.of(B, C));
        assert d.fragment.adapter.changed == 0;
        assertRetry(d);
    }

    private static void cancellationWithKnownEmptyStoresActual() {
        Service s = new Service(A);
        reset(s);
        Dialog d = new Dialog(B, LOCAL);
        d.confirm();
        assert s.removed.equals(List.of(A));
        s.request.onScopeRequestFailed("user canceled");
        drain();
        assert PrefsBridge.sets.get(SCOPED).equals(Set.of(A, B, C)) : "empty is known, not unknown";
        assert !d.selected(A) && !d.selected(B) && d.selected(LOCAL);
        assertRetry(d);
    }

    private static void partialSuccessReconcilesOnlyActual() {
        Service s = new Service(A, EXTERNAL);
        reset(s);
        Dialog d = new Dialog(B, C);
        d.confirm();
        assert s.removed.equals(List.of(A));
        assert s.added.equals(List.of(B, C));
        s.approve(B);
        drain();
        assert s.actual.equals(Set.of(B, EXTERNAL)) : "unmanaged authorization must survive";
        assert PrefsBridge.sets.get(SCOPED).equals(Set.of(A, C, LOCAL));
        assert !d.selected(A) && d.selected(B) && !d.selected(C);
        assert d.fragment.adapter.changed == 1;
        assertRetry(d);

        // The reconciled view, not the original opening selection, is the next edit baseline.
        s.actual.add(A);
        s.removed = null;
        d.select(B, C);
        d.confirm();
        assert s.removed == null && List.of(C).equals(s.added);
        s.approve(C);
        drain();
        assert d.refreshes == 1 && PrefsBridge.sets.get(SCOPED).equals(Set.of(LOCAL));
    }

    private static void unavailableInitialReadDoesNotGuess() {
        Service s = new Service(A, EXTERNAL);
        s.nullScope = true;
        reset(s);
        Dialog d = new Dialog(B);
        d.confirm();
        assert s.removed == null && s.added == null : "unknown current scope must not authorize mutations";
        assert PrefsBridge.writes == 0;
        assertRetry(d);
    }

    private static void reportedApprovalCannotOverrideServiceState() {
        Service s = new Service(A);
        reset(s);
        Dialog d = new Dialog(A, B);
        d.confirm();
        s.request.onScopeRequestApproved(List.of(B)); // No corresponding change in service truth.
        drain();
        assert PrefsBridge.writes == 1 && PrefsBridge.sets.get(SCOPED).equals(Set.of(B, C, LOCAL));
        assert !d.selected(B);
        assertRetry(d);
    }

    private static void disconnectBeforeRequestDoesNotSendToOldService() {
        Service s = new Service(A, EXTERNAL);
        reset(s);
        Dialog d = new Dialog(B);
        d.fragment.onCompleteButtonClick();
        while (!ThreadUtils.queue.isEmpty()) workerStep();
        assert s.removed.equals(List.of(A));
        assert !Handler.queue.isEmpty();
        Service next = new Service(EXTERNAL);
        ScopeManager.setService(next);
        drain();
        assert s.added == null && next.added == null;
        assert PrefsBridge.writes == 0;
        assertRetry(d);
    }

    private static void disconnectReleasesDialogAndRejectsOldReply() {
        Service s = new Service(A, EXTERNAL);
        reset(s);
        Dialog d = new Dialog(A, B);
        d.confirm();
        ScopeManager.clearService();
        drain();
        assertRetry(d);
        Service next = new Service(A, EXTERNAL);
        ScopeManager.setService(next);
        s.approve(B);
        drain();
        assert PrefsBridge.writes == 0 && next.reads == 0;
        d.confirm();
        assert next.added.equals(List.of(B));
        next.approve(B);
        drain();
        assertPrefSavedAndDismissed(d, Set.of(C, LOCAL));
    }

    private static void sameServiceRebindInvalidatesQueuedSnapshot() {
        Service s = new Service(A);
        reset(s);
        Dialog d = new Dialog(A, B);
        d.confirm();
        s.approve(B);
        while (!ThreadUtils.queue.isEmpty()) workerStep();
        assert PrefsBridge.writes == 0 : "save must be on main";
        Looper.isMain = false;
        try {
            ScopeManager.clearService();
            ScopeManager.setService(s);
        } finally {
            Looper.isMain = true;
        }
        drain();
        assert PrefsBridge.writes == 0 : "prior bind snapshot was published after rebinding the same service";
        assertRetry(d);
    }

    private static void ordinaryAndNoChangePaths() {
        Service s = new Service(A, EXTERNAL);
        reset(s);
        Dialog d = new Dialog(A, LOCAL);
        d.confirm();
        assertPrefSavedAndDismissed(d, Set.of(B, C));
        assert s.added == null && s.removed == null && s.reads == 2; // One open, one verification.

        Service ignored = new Service(B);
        reset(ignored);
        PrefsBridge.scopeSync = false;
        Dialog withoutSync = new Dialog(A);
        int readsOnOpen = ignored.reads;
        withoutSync.confirm();
        assert PrefsBridge.writes == 1 && PrefsBridge.sets.get(NORMAL).equals(Set.of(B, C, LOCAL));
        assert PrefsBridge.sets.get(SCOPED).equals(Set.of(B, C));
        assert ignored.reads == readsOnOpen && ignored.added == null && ignored.removed == null;
        assert withoutSync.fragment.mBottomSheetModal.dismissed == 1 && withoutSync.refreshes == 1;
    }

    private static void assertRetry(Dialog d) {
        assert d.fragment.confirmButton.enabled : "must allow retry";
        assert d.fragment.mBottomSheetModal.dismissed == 0 && d.refreshes == 0;
        assert Toast.shown == 1 : "exactly one failure result";
    }

    private static void assertPrefSavedAndDismissed(Dialog d, Set<String> hidden) {
        assert PrefsBridge.writes == 1 && PrefsBridge.sets.get(SCOPED).equals(hidden);
        assert d.fragment.mBottomSheetModal.dismissed == 1 && d.refreshes == 1;
    }

    private static void reset(Service service) {
        if (service == null) ScopeManager.clearService();
        else ScopeManager.setService(service);
        PrefsBridge.scopeSync = true;
        PrefsBridge.sets.clear();
        PrefsBridge.sets.put(SCOPED, Set.of(B, C));
        PrefsBridge.writes = 0;
        Toast.shown = 0;
    }

    private static void workerStep() {
        Looper.isMain = false;
        try { ThreadUtils.queue.remove().run(); }
        finally { Looper.isMain = true; }
    }

    private static void drain() {
        while (!Handler.queue.isEmpty() || !ThreadUtils.queue.isEmpty()) {
            if (!Handler.queue.isEmpty()) Handler.queue.remove().run();
            else workerStep();
        }
    }
}
