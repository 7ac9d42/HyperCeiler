"""Compile the current geometry and rollback checks; no ROM or cross-compiler required."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
INCLUDE = HERE.parents[1] / 'app/src/main/cpp'
CASES = ('workspace_geometry', 'folder_geometry', 'folder_render_snapshot', 'drop_render_snapshot',
         'folder_clone', 'indicator_pair', 'hotseat_capacity')


def main():
    cxx = os.environ.get('CXX') or shutil.which('c++') or shutil.which('clang++') or shutil.which('cl')
    if not cxx:
        raise SystemExit('Set CXX to a host C++20 compiler (for MSVC use its developer shell).')
    msvc = Path(cxx).stem.lower() == 'cl'
    with tempfile.TemporaryDirectory(prefix='hc-layout-geometry-') as tmp:
        for case in CASES:
            src = HERE / f'{case}_test.cpp'
            exe = Path(tmp) / (case + ('.exe' if os.name == 'nt' else ''))
            flags = (['/nologo', '/std:c++20', '/EHsc', '/utf-8', f'/I{INCLUDE}', src, f'/Fe:{exe}']
                     if msvc else ['-std=c++20', '-O2', '-Wall', '-Wextra', '-Werror', f'-I{INCLUDE}', src, '-o', exe])
            if not msvc and case == 'hotseat_capacity':
                # GCC warns about compact conditionals in the production header; still display them.
                flags.append('-Wno-error=misleading-indentation')
            subprocess.run([cxx, *flags], cwd=tmp, check=True, timeout=60)
            subprocess.run([exe], cwd=tmp, check=True, timeout=15)


if __name__ == '__main__':
    main()
