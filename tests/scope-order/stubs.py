# SPDX-License-Identifier: AGPL-3.0-or-later
"""Narrow Android/UI and service doubles for the production scope-order flow."""

STUBS = {
    "android.content.Context": """public class Context {
        public String getString(int id, Object... args) { return "message " + id; }
        public Object getResources() { return null; }
        public android.content.pm.PackageManager getPackageManager() { return null; }
    }""",
    "android.content.pm.PackageManager": """public class PackageManager {
        public static final int MATCH_ALL = 0;
        public Object getPackageInfo(String name, int flags) { return null; }
    }""",
    "android.os.Bundle": "public class Bundle {}",
    "android.os.Looper": """public class Looper {
        private static final Looper MAIN = new Looper();
        public static boolean isMain = true;
        public static Looper getMainLooper() { return MAIN; }
        public static Looper myLooper() { return isMain ? MAIN : null; }
    }""",
    "android.os.Handler": """public class Handler {
        public static final java.util.Queue<Runnable> queue = new java.util.ArrayDeque<>();
        public Handler(Looper looper) {}
        public boolean post(Runnable task) { return queue.add(task); }
    }""",
    "android.text.TextUtils": """public class TextUtils {
        public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
        public static String join(CharSequence sep, Iterable<String> s) { return String.join(sep, s); }
    }""",
    "android.view.View": """public class View {
        public interface OnClickListener { void onClick(View view); }
        public <T extends View> T findViewById(int id) { throw new AssertionError("unexpected inflation"); }
        public void setOnClickListener(OnClickListener listener) {}
    }""",
    "android.view.ViewGroup": "public class ViewGroup extends View {}",
    "android.view.LayoutInflater": """public class LayoutInflater {
        public View inflate(int id, ViewGroup parent, boolean attach) {
            return new View() {
                @Override @SuppressWarnings("unchecked") public <T extends View> T findViewById(int id) {
                    return (T) switch (id) {
                        case com.sevtinge.hyperceiler.R.id.recycler_view -> new androidx.recyclerview.widget.RecyclerView();
                        case com.sevtinge.hyperceiler.R.id.cancel_button, com.sevtinge.hyperceiler.R.id.confirm_button -> new android.widget.Button();
                        default -> new View();
                    };
                }
            };
        }
    }""",
    "android.widget.Button": """public class Button extends android.view.View {
        public boolean enabled = true;
        public void setEnabled(boolean value) { enabled = value; }
    }""",
    "android.widget.Toast": """public class Toast {
        public static final int LENGTH_SHORT = 0;
        public static int shown;
        public static Toast makeText(android.content.Context context, CharSequence text, int length) { return new Toast(); }
        public void show() { ++shown; }
    }""",
    "androidx.annotation.NonNull": """@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.CLASS)
    public @interface NonNull {}""",
    "androidx.annotation.Nullable": "public @interface Nullable {}",
    "androidx.fragment.app.Fragment": """import android.view.*;
    public class Fragment {
        private final android.content.Context context = new android.content.Context();
        public View view = new View();
        public View onCreateView(LayoutInflater inflater, ViewGroup parent, android.os.Bundle savedState) { return null; }
        public void onViewCreated(View view, android.os.Bundle savedState) {}
        public boolean isAdded() { return true; }
        public View getView() { return view; }
        public android.content.Context requireContext() { return context; }
        public android.content.Context getContext() { return context; }
        public android.content.Context getActivity() { return context; }
    }""",
    "androidx.recyclerview.widget.RecyclerView": """public class RecyclerView extends android.view.View {
        public static class LayoutManager {}
        public void setLayoutManager(LayoutManager manager) {}
        public void setHasFixedSize(boolean fixed) {}
        public void setAdapter(Object adapter) {}
    }""",
    "androidx.recyclerview.widget.LinearLayoutManager": """public class LinearLayoutManager extends RecyclerView.LayoutManager {
        public LinearLayoutManager(android.content.Context c) {}
    }""",
    "androidx.recyclerview.widget.GridLayoutManager": """public class GridLayoutManager extends RecyclerView.LayoutManager {
        public abstract static class SpanSizeLookup { public abstract int getSpanSize(int p); }
        public GridLayoutManager(android.content.Context c, int columns) {}
        public void setSpanSizeLookup(SpanSizeLookup lookup) {}
    }""",
    "com.sevtinge.hyperceiler.R": """public class R {
        public static class layout { public static final int fragment_custom_order = 1; }
        public static class id { public static final int recycler_view = 2, set_order_actionbar = 3,
            cancel_button = 4, confirm_button = 5; }
    }""",
    "com.sevtinge.hyperceiler.core.R": """public class R {
        public static class string {
            public static final int scope_batch_no_changes = 1, scope_batch_service_unavailable = 2,
                scope_batch_remove_failed = 3, scope_batch_updated = 4, scope_batch_request_not_approved = 5,
                scope_batch_update_failed = 6, scope_batch_request_failed = 7,
                help_cant_see_apps_desc = 8, help_cant_see_apps_desc_no_hidden = 9, help_cant_see_apps_disable = 10,
                help_cant_see_apps_uninstall = 11, help_cant_see_apps_scope = 12;
        }
    }""",
    "com.sevtinge.hyperceiler.common.log.AndroidLog": """public class AndroidLog {
        public static void e(String tag, String message, Object... cause) {}
    }""",
    "com.sevtinge.hyperceiler.common.utils.PrefsBridge": """import java.util.*;
    public class PrefsBridge {
        public static boolean scopeSync;
        public static final Map<String, Set<String>> sets = new HashMap<>();
        public static int writes;
        public static boolean getBoolean(String key, boolean fallback) { return scopeSync; }
        public static Set<String> getStringSet(String key) { return sets.getOrDefault(key, Set.of()); }
        public static void putByApp(String key, Set<String> values) { ++writes; sets.put(key, Set.copyOf(values)); }
    }""",
    "com.sevtinge.hyperceiler.home.Header": """public class Header {
        public long id;
        public int groupId, iconRes, titleRes, summaryRes, breadCrumbTitleRes, breadCrumbShortTitleRes, inflatedXml;
        public CharSequence title, summary, breadCrumbTitle, breadCrumbShortTitle, key;
        public Object intent, extras, fragmentArguments;
        public String fragment;
        public boolean displayStatus;
        public CharSequence getTitle(Object resources) { return title; }
    }""",
    "com.sevtinge.hyperceiler.home.HomePageFragment": """public class HomePageFragment {
        public static int getHomeHeadersResourceId() { return 0; }
    }""",
    "com.sevtinge.hyperceiler.home.adapter.DraggableCardAdapter": """import com.sevtinge.hyperceiler.home.Header;
    import java.util.List;
    public class DraggableCardAdapter {
        private final List<Header> data;
        public int changed;
        public DraggableCardAdapter(android.content.Context c, List<Header> data) { this.data = data; }
        public List<Header> getData() { return data; }
        public int getItemCount() { return data.size(); }
        public int getItemViewType(int position) { return 0; }
        public void notifyDataSetChanged() { ++changed; }
    }""",
    "com.sevtinge.hyperceiler.home.utils.HeaderUtils": """public class HeaderUtils {
        public static void loadHeadersFromResource(android.content.Context c, int id, java.util.List<?> out) {}
    }""",
    "com.sevtinge.hyperceiler.utils.LanguageHelper": """public class LanguageHelper {
        public static java.util.Locale getCurrentLocale(android.content.Context c) { return java.util.Locale.ROOT; }
    }""",
    "com.sevtinge.hyperceiler.utils.PackagesUtils": """public class PackagesUtils {
        public static boolean checkAppStatus(android.content.Context c, String packageName) { return false; }
    }""",
    "com.sevtinge.hyperceiler.utils.ThreadUtils": """import java.util.concurrent.*;
    public class ThreadUtils {
        public static final java.util.Queue<Runnable> queue = new java.util.ArrayDeque<>();
        public static CompletableFuture<Void> postOnBackgroundThread(Runnable task) {
            return CompletableFuture.runAsync(task, queue::add);
        }
        public static <T> CompletableFuture<T> postOnBackgroundThread(Callable<T> task) {
            throw new AssertionError("unexpected use of Callable");
        }
    }""",
    "fan.bottomsheet.BottomSheetModal": """public class BottomSheetModal {
        public int dismissed;
        public void dismiss() { ++dismissed; }
    }""",
    "io.github.libxposed.service.XposedService": """import java.util.List;
    public abstract class XposedService {
        public interface OnScopeEventListener {
            void onScopeRequestApproved(List<String> approved);
            void onScopeRequestFailed(String message);
        }
        @androidx.annotation.NonNull public abstract List<String> getScope();
        public abstract void removeScope(List<String> packages);
        public abstract void requestScope(List<String> packages, OnScopeEventListener listener);
    }""",
}
