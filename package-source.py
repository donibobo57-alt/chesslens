#!/usr/bin/env python3
"""Embed complete corresponding source and build scripts, excluding generated/private files."""
from pathlib import Path
import zipfile
root=Path(__file__).resolve().parent
out=root/'app/src/main/assets/ChessLens-source.zip'
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted(root.rglob('*')):
        rel=p.relative_to(root)
        if p.name.startswith("libsf") and p.suffix==".so" or p.suffix==".nnue": continue
        if not p.is_file() or p==out or any(x in rel.parts for x in ['build','.gradle','.git']): continue
        if p.name in ['local.properties'] or p.suffix in ['.jks','.keystore','.apk']: continue
        z.write(p,'ChessLens/'+str(rel))
print(out)
