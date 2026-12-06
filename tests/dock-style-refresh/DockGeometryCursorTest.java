// SPDX-License-Identifier: AGPL-3.0-or-later
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

interface Cursor {}
final class MatrixCursor implements Cursor {
    final String[] columns;
    Object[] row;
    MatrixCursor(String[] columns, int expectedRows) { this.columns = columns.clone(); }
    RowBuilder newRow() { row = new Object[columns.length]; return new RowBuilder(); }
    final class RowBuilder {
        private int index;
        void add(Object value) { row[index++] = value; }
    }
}

final class SharedPreferences {
    Map<String, Object> physical = new HashMap<>();
    int containsReads, typedReads, snapshots, snapshotReads, copied;
    Runnable afterRead = () -> {};
    boolean unavailable;

    private void afterRead() {
        var pending = afterRead;
        afterRead = () -> {};
        pending.run();
    }
    boolean contains(String key) {
        containsReads++;
        return physical.containsKey(key);
    }
    private Object read(String key, Object fallback) {
        typedReads++;
        Object value = physical.getOrDefault(key, fallback);
        afterRead();
        return value;
    }
    boolean getBoolean(String key, boolean fallback) { return (Boolean) read(key, fallback); }
    int getInt(String key, int fallback) { return (Integer) read(key, fallback); }
    String getString(String key, String fallback) { return (String) read(key, fallback); }
    Map<String, ?> getAll() {
        if (unavailable) throw new IllegalStateException("store temporarily unavailable");
        snapshots++;
        copied += physical.size();
        Map<String, Object> snapshot = new HashMap<>(physical) {
            @Override public Object get(Object key) { snapshotReads++; return super.get(key); }
        };
        afterRead();
        return snapshot;
    }
}

public class DockGeometryCursorTest {
    private static final String PREFIX = "prefs_key_";
    private static final String[] KEYS = {"home_dock_bg_custom_enable", "home_dock_add_blur", "home_dock_bg_color",
        "home_dock_bg_height", "home_dock_bg_margin_horizontal", "home_dock_bg_margin_bottom", "home_dock_bg_radius", "home_other_home_mode"};
    private static final String[] COLUMNS = {"custom_enable", "add_blur", "bg_color", "bg_height", "margin_horizontal",
        "margin_bottom", "bg_radius", "home_mode"};
    private static final Object[] ORIGINAL = {1, "2", 10, 100, 30, 0, 12, "0"};
    private static final Object[] REPLACEMENT = {0, "3", 90, 220, 0, 12, 16, "1"};

    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }
    private static Map<String, Object> store(Object[] row, int size) {
        var map = new HashMap<String, Object>();
        for (int i = 0; i < KEYS.length; i++) map.put(PREFIX + KEYS[i], i == 0 ? row[i].equals(1) : row[i]);
        for (int i = KEYS.length; i < size; i++) map.put(PREFIX + "unrelated_" + i, i);
        return map;
    }

    public static void main(String[] args) {
        boolean atomic = true;
        for (int size : new int[]{16, 2048}) {
            var prefs = new SharedPreferences();
            var provider = new GeometryProvider(prefs);
            prefs.physical = store(ORIGINAL, size);
            MatrixCursor normal = (MatrixCursor) provider.queryGeometry();
            check(Arrays.equals(normal.columns, COLUMNS) && Arrays.equals(normal.row, ORIGINAL), "normal geometry/columns changed");
            System.out.printf("%d prefs: contains=%d, typed=%d, getAll=%d, snapshotLookups=%d, entriesCopied=%d%n",
                size, prefs.containsReads, prefs.typedReads, prefs.snapshots, prefs.snapshotReads, prefs.copied);
            // Replace the entire map at a controlled read boundary (one editor commit).
            prefs.afterRead = () -> prefs.physical = store(REPLACEMENT, size);
            MatrixCursor raced = (MatrixCursor) provider.queryGeometry();
            atomic &= Arrays.equals(raced.row, ORIGINAL) || Arrays.equals(raced.row, REPLACEMENT);
            check(Arrays.equals(((MatrixCursor) provider.queryGeometry()).row, REPLACEMENT), "next query failed to see commit");
        }
        var prefs = new SharedPreferences();
        var provider = new GeometryProvider(prefs);
        prefs.physical.put(PREFIX + KEYS[0], "false");
        prefs.physical.put(PREFIX + KEYS[1], 1);
        prefs.physical.put(PREFIX + KEYS[2], 0L);
        prefs.physical.put(PREFIX + KEYS[3], 0);
        prefs.physical.put(PREFIX + KEYS[4], 4);
        prefs.physical.put(PREFIX + KEYS[7], "0");
        check(Arrays.equals(((MatrixCursor) provider.queryGeometry()).row, new Object[]{null, null, null, 0, 4, null, null, "0"}),
            "malformed/absent values and explicit zero no longer distinct");
        check(atomic, "one cursor mixed two committed preference maps");
        prefs.unavailable = true;
        check(provider.queryGeometry() == null, "unreadable store must not publish defaults to client");
        System.out.println("PASS: one committed Dock row, ordered columns, null/type/zero and unreadable store");
    }
}
