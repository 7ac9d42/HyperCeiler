# OS4 native launcher validation

Run `python3 tests/home-layout-native/run_geometry.py` with a host C++20 compiler (`CXX`, `c++`, `clang++`, or MSVC `cl` in its developer shell). It builds and runs seven small checks against production headers: workspace/folder coordinates, rendered snapshots and cloned grids, drop geometry, indicator displacement, and capacity rollback. Only temporary files are written. These synthetic frames do not validate ROM addresses or on-device effects.

`python3 tests/home-layout-native/run_phone_grid_refresh.py` checks the production
phone-grid refresh branch, patch planner, and rollback against prevalidated
synthetic sites in ordinary host memory. It requires Linux/WSL and no ROM files.
It confirms dimension changes, exact restoration on disable, and re-enable;
it does not validate ROM site discovery or execute any patched instructions.

`python3 tests/home-layout-native/run_panel_gate.py` runs the layout worker's
production panel gate with a fake clock and transport, with and without Dock.
It checks that a failed IPC after a hidden reply permits maintenance without
speeding up the 10-second probe cadence. It does not exercise real Binder.

`run_symbol_reset.sh` checks that a child reset allows a fresh symbol read after a cached failure. [Endpoint and authorization checks](../hyos-control/README.md) cover the Java side separately.
