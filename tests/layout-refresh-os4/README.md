# First-render layout bootstrap

Run `python3 tests/layout-refresh-os4/run.py` with a C++20 compiler. No launcher image is needed. The test compiles the current first-render bootstrap with a host slot backend and controllable image/configuration availability.

A missing configuration or late image must allow a later attempt. Once an installation was attempted, repeated property reads must not install again, even if an optional feature is missing or the backend failed. Registered slots remain available to the worker. The test also checks that first-frame layout uses the requested grid and geometry, and that unready features stay inactive. It does not test native address discovery, Flutter redraws or device frame times.
