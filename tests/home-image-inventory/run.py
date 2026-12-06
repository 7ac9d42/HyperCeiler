# SPDX-License-Identifier: AGPL-3.0-or-later
"""Check production image selection and caller mapping ownership."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
base = 'app/src/main/cpp/targets/home/'


def source(path):
    return (ROOT / base / path).read_text(encoding='utf-8')


header = source('tweaks/image.h')
header = header[header.index('namespace home_layout_engine'):header.index('void DumpLoadedLibraries(')] + '}\n'
body = source('tweaks/image.cpp')
start = body.index('static bool FindMappedApkImage(')
body = body[start:body.index('bool RangeInImage(')]
caller = source('home_layout_hooks.cpp')
caller = caller[caller.index('std::optional<std::string> launcher_apk('):caller.index('bool ensure_dart_library() {')]
text = (HERE / 'Inventory.fixture').read_text(encoding='utf-8')
text = text.replace('// HEADER', header).replace('// SELECT', body).replace('// CALLER', caller)
with tempfile.TemporaryDirectory(prefix='hc-home-inventory-') as temp:
    p = Path(temp)
    cpp = p / 'test.cpp'
    exe = p / ('test.exe' if os.name == 'nt' else 'test')
    cpp.write_text(text, encoding='utf-8')
    cxx = os.environ.get('CXX') or shutil.which('c++') or shutil.which('cl') or 'c++'
    flags = (['/nologo', '/std:c++20', '/EHsc', '/O2', '/utf-8', f'/Fe:{exe}', str(cpp)]
             if Path(cxx).stem.lower() == 'cl' else
             ['-std=c++20', '-O2', '-Wall', '-Wextra', '-Werror', str(cpp), '-o', str(exe)])
    subprocess.run([cxx, *flags], cwd=p, check=True, timeout=45)
    subprocess.run([str(exe)], check=True, timeout=15)
