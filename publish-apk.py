"""Reassemble an existing signed APK using the checkout's offline resources."""
import hashlib
import lzma
from pathlib import Path
import struct
import sys
import zlib

output = Path(sys.argv[1])
expected_digest = sys.argv[2]
with lzma.open(Path(__file__).with_name("practice-payload.xz"), "rb") as src, output.open("wb") as apk:
    while True:
        count, path_length, method = struct.unpack("<IHB", src.read(7))
        apk.write(src.read(count))
        if not path_length:
            break
        name = Path(src.read(path_length).decode())
        if name.is_absolute() or ".." in name.parts:
            raise ValueError(name)
        asset = Path("android/app/src/main/assets") / name
        if not asset.exists():
            asset = Path("parser/assets") / name
        data = asset.read_bytes()
        apk.write(zlib.compress(data, method)[2:-4] if method else data)
with output.open("rb") as apk:
    actual = hashlib.file_digest(apk, "sha256").hexdigest()
print(output, actual)
if actual != expected_digest:
    raise ValueError("APK checksum mismatch")
