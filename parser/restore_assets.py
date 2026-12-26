"""Restore offline EGE100 data from this checkout, without modifying local edits."""
import hashlib
import json
import lzma
import re
import shutil
import sqlite3
import tarfile
import tempfile
from pathlib import Path

PARSER = Path(__file__).resolve().parent
ROOT = PARSER.parent
ARCHIVES = ROOT / "corpus"
ASSETS = PARSER / "assets"
ANDROID = ROOT / "android/app/src/main/assets"
JSON_FILES = [
    ROOT / "accent_words.json",
    *(PARSER / f"{name}.json" for name in (
        "fipi_variants", "quotes", "rules", "word_blanks", "problem_letter_gaps",
    )),
    *(PARSER / "data" / f"{name}.json" for name in (
        "derivatives", "geometric_formulas", "log_power_properties", "paronyms",
        "pleonasms", "short_multiplication_formulas", "trig_values", "word_collocations",
    )),
]


def checksum(stream):
    digest = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(block)
    return digest.hexdigest()


def install(stream, target):
    if target.resolve() != target:
        raise ValueError(f"Unexpected link or path: {target}")
    if target.exists():
        with target.open("rb") as current:
            if checksum(current) != checksum(stream):
                raise FileExistsError(f"Local file differs. Back it up before restoring: {target}")
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    out = tempfile.NamedTemporaryFile(dir=target.parent, delete=False)
    staged = Path(out.name)
    try:
        with out:
            shutil.copyfileobj(stream, out)
        staged.rename(target)
    finally:
        staged.unlink(missing_ok=True)


def restore():
    archives = []
    for line in (ARCHIVES / "SHA256SUMS").read_text().splitlines():
        expected, name = line.split()
        path = ARCHIVES / name
        with path.open("rb") as f:
            if checksum(f) != expected:
                raise ValueError(f"Invalid checksum: {path}")
        if name.endswith(".tar.xz"):
            archives.append(path)

    db = PARSER / "corpus.db"
    with lzma.open(ARCHIVES / "corpus.db.xz") as src:
        install(src, db)
    conn = sqlite3.connect(db.as_uri() + "?mode=ro&immutable=1", uri=True)
    try:
        if conn.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
            raise ValueError("Database integrity check failed")
        if conn.execute("PRAGMA foreign_key_check").fetchone():
            raise ValueError("Invalid database references")
        count = conn.execute("SELECT COUNT(*) FROM problems").fetchone()[0]
        if not count or conn.execute(
            "SELECT 1 FROM problems p LEFT JOIN solutions s ON p.id=s.problem_id "
            "WHERE s.problem_id IS NULL LIMIT 1"
        ).fetchone():
            raise ValueError("Missing problems or solutions")
        paths = set()
        for statement, solution, images in conn.execute(
            "SELECT statement_html, solution_html, images_json "
            "FROM problems p JOIN solutions s ON p.id=s.problem_id"
        ):
            paths.update(json.loads(images or "[]"))
            paths.update(re.findall(r"""(?i)\ssrc=["']([^"']+)""", statement + solution))
        print(f"{count} problems")
    finally:
        conn.close()

    images = 0
    for path in archives:
        with tarfile.open(path, "r|xz") as archive:
            for entry in archive:
                if not entry.isfile() or not re.fullmatch(
                    r"(_formulas/[0-9a-f]{2}/[0-9a-f]{32}\.svg|[0-9]+/img_[0-9]+\.(svg|png))",
                    entry.name,
                ):
                    raise ValueError(f"Invalid archive member: {entry.name}")
                with archive.extractfile(entry) as src:
                    install(src, ASSETS / entry.name)
                images += 1
        print(f"{path.name} OK")
    for path in (ARCHIVES / "png").glob("*/img_*.png"):
        with path.open("rb") as src:
            install(src, ASSETS / path.relative_to(ARCHIVES / "png"))
        images += 1
    missing = sorted(path for path in paths if not (ASSETS / path).is_file())
    if missing:
        raise ValueError(f"{len(missing)} missing images, including {missing[:3]}")
    for path in JSON_FILES:
        # Keep the existing cloud setup's second Android asset root.
        target = ANDROID / path.name
        if path.name == "word_collocations.json" and not target.exists():
            target = ASSETS / path.name
        with path.open("rb") as src:
            install(src, target)
    with db.open("rb") as src:
        install(src, ANDROID / db.name)
    (PARSER / ".restored.sha256").write_bytes((ARCHIVES / "SHA256SUMS").read_bytes())
    print(f"{images} images and {len(JSON_FILES)} JSON files ready")


if __name__ == "__main__":
    restore()
