#!/usr/bin/env python3
"""Recompress an APK without changing any entry contents.

Run zipalign and apksigner on the output before distributing it.
"""

import argparse
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


def drop_signature(name: str) -> bool:
    # A new signature covers the new layout. Discard legacy JAR signatures too.
    return name.startswith("META-INF/") and (
        name.upper() == "META-INF/MANIFEST.MF" or name.upper().endswith((".SF", ".RSA", ".DSA", ".EC"))
    )


def write_entry(archive, entry, data, force_deflate=False):
    # Old ZIP alignment fields refer to the layout of the original file.
    entry.extra = b""
    if force_deflate:
        entry.compress_type = ZIP_DEFLATED
    level = (9 if force_deflate or entry.filename.startswith("assets/") else 1) if entry.compress_type == ZIP_DEFLATED else None
    archive.writestr(entry, data, compresslevel=level)


def compact(source: Path, destination: Path) -> None:
    with ZipFile(source) as original, ZipFile(destination, "x") as archive:
        for entry in original.infolist():
            if not drop_signature(entry.filename):
                write_entry(archive, entry, original.read(entry))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    compact(args.source, args.destination)
