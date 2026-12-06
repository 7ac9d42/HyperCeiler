# SPDX-License-Identifier: AGPL-3.0-or-later
"""Exercise the actual dock_geometry row builder and account for preference reads."""
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

SOURCE = HERE.parents[1] / ('library/libhook/src/main/java/com/sevtinge/hyperceiler/'
                           'libhook/provider/SharedPrefsProvider.java')
source = SOURCE.read_text(encoding='utf-8')
assert 'return dockGeometryCursor();' in source
kinds = source[source.index('    private static final String KIND_BOOLEAN'):source.index('    SharedPreferences prefs;')]
spec = source[source.index('    private static final String[][] DOCK_GEOMETRY_KEYS'):source.index('    @Override\n    public boolean onCreate')]
row = source[source.index('    private Cursor dockGeometryCursor()'):source.index('    private boolean isValidPath(')]
with TemporaryDirectory(prefix='hc-dock-geometry-source-') as tmp:
    fixture = Path(tmp) / 'GeometryProvider.java'
    fixture.write_text('''import java.util.Map;
    class GeometryProvider {
        final SharedPreferences prefs;
        GeometryProvider(SharedPreferences prefs) { this.prefs = prefs; }
        Cursor queryGeometry() { return dockGeometryCursor(); }
    ''' + kinds + spec + row + '}', encoding='utf-8')
    run_fixture([fixture, HERE / 'DockGeometryCursorTest.java'], {}, 'DockGeometryCursorTest')
