#!/usr/bin/env python3
"""Create a reproducible, installable CodeOrbit extension archive."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

root = Path(__file__).resolve().parent.parent
source = root / 'chrome-extension'
target = root / 'frontend' / 'public' / 'codeorbit-extension.zip'
directories = {'background', 'content', 'icons', 'popup', 'utils'}
files = [source / 'manifest.json']
for directory in sorted(directories):
    files.extend(path for path in (source / directory).rglob('*') if path.is_file())
target.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(target, 'w', compression=ZIP_DEFLATED, compresslevel=9) as archive:
    for path in sorted(files, key=lambda p: p.relative_to(source).as_posix()):
        info = ZipInfo(path.relative_to(source).as_posix(), date_time=(2020, 1, 1, 0, 0, 0))
        info.compress_type = ZIP_DEFLATED
        info.external_attr = 0o644 << 16
        archive.writestr(info, path.read_bytes(), compresslevel=9)
print(f'Created {target.relative_to(root)} with {len(files)} files')
