# Dock preference and refresh contracts

- `python3 tests/dock-style-refresh/run.py` compiles the current `PrefsBridge` and style/geometry refresh gates against JVM fixtures. Checks include failed commits, hook-side read-only access, duplicate notifications, writes arriving during a read, retry limits and retirement.
- `python3 tests/dock-style-refresh/run_geometry_cursor.py` changes the backing preferences mid-query and checks that all returned geometry fields come from one snapshot.

Use `JAVA_HOME` or the [configured JDK](../PORTABILITY.md). These checks do not render a Dock window or verify a WMS traversal on a device.
