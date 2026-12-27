#!/usr/bin/env python3
"""Recompress an APK without changing any entry contents.

Run zipalign and apksigner on the output before distributing it.
"""

import argparse
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


def compact(source: Path, destination: Path) -> None:
    with ZipFile(source) as original, ZipFile(destination, "x") as archive:
        for entry in original.infolist():
            # A new signature covers the new layout. Discard any legacy JAR signatures too.
            if entry.filename.startswith("META-INF/") and (
                entry.filename.upper() == "META-INF/MANIFEST.MF"
                or entry.filename.upper().endswith((".SF", ".RSA", ".DSA", ".EC"))
            ):
                continue
            data = original.read(entry)
            # Old ZIP alignment fields refer to the layout of the original file.
            entry.extra = b""
            level = (9 if entry.filename.startswith("assets/") else 1) if entry.compress_type == ZIP_DEFLATED else None
            archive.writestr(entry, data, compresslevel=level)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    compact(args.source, args.destination)
