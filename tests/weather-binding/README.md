# Weather guard header provenance

The `generate.py` files in `weather-binding`, `weather-card-binding`, `weather-material-binding` and `weather-card-lifetime` produce checked-in headers under `app/src/main/cpp/targets/weather`. They are **not test runners or build prerequisites**. Regeneration requires the exact vendor ELF images and external extraction inputs identified by each generator; other ROMs cannot be substituted. Use `--check` for read-only comparison of the generated header (consult `--help` for required output arguments).
