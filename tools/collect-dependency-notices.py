#!/usr/bin/env python3
"""Collect embedded notices from selected releaseRuntimeClasspath archives, offline.

Input: UTF-8 TSV, component<TAB>absolute path to the original AAR/JAR, one external
artifact per row. Do not use a cache listing, a list of declared dependencies or
transformed classes.jar files: those are not the resolved release artifacts.
Usage: python3 tools/collect-dependency-notices.py resolved.tsv licenses/Dependency-notices.txt
"""

import argparse
import io
import re
import zipfile
from collections import defaultdict
from pathlib import Path, PurePosixPath


# Standard legal text names and SPDX/license texts inside an explicitly named
# licenses directory. In particular, don't mistake compiled License*.class,
# license reports, unrelated resources or third-party executable code for notices.
NAME = re.compile(r'(?:licen[cs]es?|notice[s]?|copying|copyright|third[-_ ]party[-_ ](?:licen[cs]es?|notices?)|dependencies)(?:[-_. ][\w.+-]+)?', re.I)
TEXT = {'', '.txt', '.md', '.rst'}


def is_notice(name):
    path = PurePosixPath(name)
    if name.endswith('/') or path.suffix.lower() in {'.class', '.dex', '.xml', '.json', '.html', '.properties'}:
        return False
    if re.fullmatch(r'AL2\.0|LGPL2\.1|(?:COPYING|LICEN[CS]E)\.(?:APACHE2?|BSD|GPL[23]?|LGPL[23]?|MIT)', path.name, re.I):
        return True
    if NAME.fullmatch(path.name) and path.suffix.lower() in TEXT:
        return True
    return (path.suffix.lower() in TEXT and
            any(parent.lower() in {'licenses', 'licences'} for parent in path.parts[:-1]))


def collect(archive, prefix, sink, aar=False):
    for item in archive.infolist():
        name = item.filename
        if is_notice(name):
            # Fail rather than ship garbled or truncated terms. Normalize line
            # endings only; retain authors, terms, and distinct texts in full.
            text = archive.read(item).decode('utf-8-sig').replace('\r\n', '\n').replace('\r', '\n')
            if '\0' in text:
                raise ValueError(f'Not a text notice: {prefix}{name}')
            if text.strip():
                sink[text].add(prefix + name)
        elif aar and (name == 'classes.jar' or re.fullmatch(r'libs/[^/]+\.jar', name)):
            with zipfile.ZipFile(io.BytesIO(archive.read(item))) as jar:
                collect(jar, prefix + name + '!/', sink)


def render(tsv):
    sources = defaultdict(set)
    missing = []
    selected = {}
    for line in tsv.read_text(encoding='utf-8-sig').splitlines():
        if not line.strip():
            continue
        component, name = line.split('\t')
        path = Path(name)
        if component.count(':') != 2 or path.suffix.lower() not in {'.jar', '.aar'} or not path.is_absolute():
            raise ValueError(f'Expected external component and absolute JAR/AAR: {line}')
        key = f'{component} ({path.name})'
        if key in selected:
            if path == selected[key]:
                continue  # A single artifact may be selected by multiple variants.
            raise ValueError(f'Ambiguous paths for artifact: {key}')
        selected[key] = path
        notices = defaultdict(set)
        with zipfile.ZipFile(path) as archive:
            collect(archive, key + '!/', notices, path.suffix.lower() == '.aar')
        if not notices:
            missing.append(key)
        for text, locations in notices.items():
            sources[text].update(locations)
    if not selected or not sources:
        raise ValueError('No selected artifacts or no embedded notice texts found')
    parts = ['Embedded third-party license and attribution texts\n',
             'Scope: identified text files in external AAR/JAR artifacts selected for :app:releaseRuntimeClasspath, including their classes.jar and libs/*.jar. This is not a list of every work in the APK or a determination of licensing or permission. Identical texts are printed once with their archive locations.\n',
             f'Archives inspected: {len(selected)}; archives with identified text: {len(selected) - len(missing)}; distinct texts: {len(sources)}.\n']
    if missing:
        parts.extend(['Archives without an identified embedded text (this does not imply absence of a license):\n', '\n'.join(sorted(missing)) + '\n'])
    for text, locations in sorted(sources.items(), key=lambda pair: sorted(pair[1])):
        parts.extend(['=' * 72, 'Source archive entries:\n' + '\n'.join(sorted(locations)), '-' * 72, text])
    return '\n'.join(parts).rstrip('\n') + '\n'


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('tsv', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    result = render(args.tsv)
    args.output.write_bytes(result.encode('utf-8'))
