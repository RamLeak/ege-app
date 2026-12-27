#!/usr/bin/env python3
"""Build a lean practice package from a Gradle APK and its optional math media."""
import argparse
from hashlib import sha256
from html import unescape
import json
from pathlib import Path
import re
import shutil
import sqlite3
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from compact_apk import drop_signature, write_entry

SRC = re.compile(r'''\bsrc\s*=\s*["']([^"']+)["']''', re.IGNORECASE)
RULE = '<div><span style="font-weight:bold">Правило:'


def sources(html):
    return {unescape(path).removeprefix("./").lstrip("/") for path in SRC.findall(html or "")}


def compact_corpus(corpus):
    images = {"rus": set(), "mathb": set()}
    rules = {}
    replacements = []
    with sqlite3.connect(corpus) as db:
        tasks = db.execute("""
            SELECT p.subject_id, sub.slug, p.id, p.statement_html, s.solution_html
            FROM problems p JOIN subjects sub ON sub.id = p.subject_id
            LEFT JOIN solutions s ON s.problem_id = p.id ORDER BY p.id
        """)
        for _, subject, pid, statement, solution in tasks:
            images[subject].update(sources(statement) | sources(solution))
            if solution and RULE in solution:
                short, tail = solution.split(RULE, 1)
                rule = RULE + tail
                if rule not in rules:
                    rules[rule] = str(len(rules) + 1)
                replacements.append((f'{short}<!--ege-rule:{rules[rule]}-->', pid))
        db.executemany("UPDATE solutions SET solution_html=? WHERE problem_id=?", replacements)
        db.commit()
        db.execute("VACUUM")
        if db.execute("PRAGMA quick_check").fetchone()[0] != "ok":
            raise ValueError("Compacted corpus failed SQLite integrity check")
    return images, {f"assets/solution_rules/{key}.html": rule.encode() for rule, key in rules.items()}


def build(source, destination, pack, version):
    with TemporaryDirectory() as directory, ZipFile(source) as original:
        corpus = Path(directory) / "corpus.db"
        with original.open("assets/corpus.db") as data, corpus.open("wb") as target:
            shutil.copyfileobj(data, target)
        media, rules = compact_corpus(corpus)
        # Keep assets referenced by other bundled content, including handbook JSON.
        for entry in original.infolist():
            if entry.filename.startswith("assets/") and entry.filename.endswith(".json"):
                contents = original.read(entry).decode().replace(r'\"', '"')
                media["rus"].update(sources(contents))
        exclusive = media["mathb"] - media["rus"]
        removed = set()
        with ZipFile(pack, "x") as archive:
            for path in sorted(exclusive):
                name = f"assets/{path}"
                if name not in original.NameToInfo:
                    continue
                write_entry(archive, ZipInfo(path), original.read(name), force_deflate=True)
                removed.add(name)
        with pack.open("rb") as stream:
            digest = sha256()
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
        filename = f"EGE100-Math-{version}.zip"
        metadata = {
            "url": f"https://github.com/RamLeak/ege-app/releases/download/v{version}-practice/{filename}",
            "sha256": digest.hexdigest(),
            "bytes": pack.stat().st_size,
            "entries": len(removed),
        }
        with ZipFile(destination, "x") as output:
            for entry in original.infolist():
                name = entry.filename
                if name in removed or drop_signature(name):
                    continue
                data = corpus.read_bytes() if name == "assets/corpus.db" else original.read(entry)
                write_entry(output, entry, data)
            for name, data in rules.items():
                write_entry(output, ZipInfo(name), data, force_deflate=True)
            write_entry(output, ZipInfo("assets/math_media_pack.json"), json.dumps(metadata).encode(), force_deflate=True)
        print(f"Extracted {len(removed)} math-only assets and compacted {len(rules)} rule fragments")
        print(f"APK {destination.stat().st_size:,} bytes, optional media {pack.stat().st_size:,} bytes")
        print(digest.hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    parser.add_argument("math_pack", type=Path)
    parser.add_argument("version")
    args = parser.parse_args()
    build(args.source, args.destination, args.math_pack, args.version)
