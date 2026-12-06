#!/usr/bin/env python3
"""Execute the full production media drawable with a host coverage recorder."""
from pathlib import Path
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from drawable_host_tools import LIBHOOK, run_geometry


def main():
    host = Path(__file__).resolve().parent / 'host'
    sources = [LIBHOOK / 'rules/systemui/controlcenter/media3/CustomBackgroundDrawableOS4.kt',
               LIBHOOK / 'utils/hookapi/systemui/controlcenter/media/MediaViewColorConfig.kt']
    return run_geometry(host, sources, 'hc-cover-geometry-', mixed_java=True)


if __name__ == '__main__':
    sys.exit(main())
