#!/usr/bin/env python3
"""Execute the full production ambient drawable with a host coverage simulation."""
from pathlib import Path
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from drawable_host_tools import LIBHOOK, run_geometry


def main():
    base = LIBHOOK / 'utils/hookapi/systemui/controlcenter/drawable'
    host = Path(__file__).resolve().parent / 'host'
    return run_geometry(host, [base / 'AmbientLightDrawable.kt', base / 'AnimationState.kt'],
                        'hc-ambient-geometry-')


if __name__ == '__main__':
    sys.exit(main())
