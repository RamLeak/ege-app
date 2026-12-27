"""Rebuild the offline passage index from exact public problem pages."""
import argparse
import concurrent.futures
import html as markup
import json
import random
import sqlite3
import threading
import time
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from lxml import etree, html

ROOT = Path(__file__).resolve().parent
TYPES = (1, 2, 3, 23, 24, 25, 26, 27)
ALLOWED = {"b", "strong", "i", "em", "u", "br", "sup", "sub"}


def clean(node):
    if node.tag in {"script", "style", "iframe", "button"}:
        return ""
    tag = node.tag if isinstance(node.tag, str) else ""
    contents = markup.escape((node.text or "").replace("\u00ad", ""))
    contents += "".join(clean(child) + markup.escape((child.tail or "").replace("\u00ad", "")) for child in node)
    if tag == "br":
        return "<br>"
    return f"<{tag}>{contents}</{tag}>" if tag in ALLOWED else contents


def parse(payload, external_id):
    document = html.fromstring(payload)
    nodes = document.xpath('//*[@id=$id and @data-text_id and contains(@class,"probtext")]',
                           id=f"text{external_id}")
    if len(nodes) != 1:
        return None
    node = nodes[0]
    ancestor = node.xpath('ancestor::div[contains(@class,"prob_maindiv")][1]')
    if not ancestor or not ancestor[0].xpath('.//a[@href=$url]', url=f"/problem?id={external_id}"):
        return None
    paragraphs = node.xpath('.//*[contains(concat(" ",normalize-space(@class)," ")," pbody ")]//p')
    kept = [
        f"<p>{clean(p)}</p>" for p in paragraphs
        if p.text_content().strip() and not p.xpath('.//img | .//center')
    ]
    text = "".join(kept)
    return (node.get("data-text_id"), text) if 120 <= len(text) <= 46000 and kept else None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=ROOT / "russian_passages.json")
    parser.add_argument("--download", action="store_true")
    args = parser.parse_args()
    args.cache.mkdir(parents=True, exist_ok=True)
    with sqlite3.connect(ROOT / "corpus.db") as db:
        rows = db.execute(
            "SELECT p.id,p.sdamgia_id,t.number FROM problems p JOIN problem_types t ON t.id=p.type_id "
            "WHERE p.subject_id=(SELECT id FROM subjects WHERE slug='rus') AND t.number IN (1,2,3,23,24,25,26,27)"
        ).fetchall()
    # Nearby source IDs often form a complete group. Prioritize a sample across the catalogue.
    buckets = {}
    for row in rows:
        buckets.setdefault(int(row[1]) // 50, []).append(row)
    keys = sorted(buckets)
    random.Random(12).shuffle(keys)
    rows = [row for key in keys for row in buckets[key]]
    stop = threading.Event()
    lock = threading.Lock()
    next_request = 0.0

    def load(row):
        nonlocal next_request
        problem_id, external_id, number = row
        path = args.cache / f"{problem_id}.html"
        try:
            if not path.exists():
                if not args.download or stop.is_set():
                    return None
                with lock:
                    time.sleep(max(0, next_request - time.monotonic()))
                    next_request = time.monotonic() + 0.45
                if stop.is_set():
                    return None
                request = Request(f"https://rus-ege.sdamgia.ru/problem?id={external_id}",
                                  headers={"User-Agent": "EGE100 offline passage restoration"})
                with urlopen(request, timeout=16) as response:
                    payload = response.read(2_500_001)
                if len(payload) > 2_500_000:
                    return None
                path.write_bytes(payload)
            parsed = parse(path.read_bytes(), external_id)
            return (problem_id, number, *parsed) if parsed else None
        except HTTPError as error:
            if error.code in (403, 429):
                stop.set()
                print(f"Stopped requests after HTTP {error.code}", flush=True)
        except (URLError, TimeoutError, etree.ParserError) as error:
            print(f"Could not read {external_id}: {error}", flush=True)
        return None

    contents = {}
    coverage = {number: 0 for number in TYPES}
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        for index, result in enumerate(executor.map(load, rows), 1):
            if result:
                pid, number, group, text = result
                contents.setdefault((group, text), []).append([pid, number])
                coverage[number] += 1
            if args.download and index % 50 == 0:
                print(index, coverage, flush=True)
    recovered = [
        {"source": group, "html": text, "problems": sorted(problems)}
        for (group, text), problems in sorted(contents.items())
    ]
    args.output.write_text(json.dumps(recovered, ensure_ascii=False, separators=(",", ":")) + "\n")
    print("Passages by exercise:", coverage, "Distinct source texts:", len(recovered))


if __name__ == "__main__":
    main()
