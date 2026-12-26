"""Reinsert the offline assets from the pinned source tree into the signed APK."""
import hashlib
import lzma
from pathlib import Path
import struct
import zlib

apk = Path("EGE100-Russian.apk")
with lzma.open(Path(__file__).with_name("practice-payload.xz"), "rb") as src, apk.open("wb") as out:
    while True:
        count, path_len, method = struct.unpack("<IHB", src.read(7))
        out.write(src.read(count))
        if not path_len:
            break
        name = Path(src.read(path_len).decode())
        if name.is_absolute() or ".." in name.parts:
            raise ValueError(name)
        asset = Path("android/app/src/main/assets") / name
        if not asset.exists():
            asset = Path("parser/assets") / name
        data = asset.read_bytes()
        out.write(zlib.compress(data, 1)[2:-4] if method == 8 else data)
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
print(apk, digest)
if digest != "3420b01a19b42bdbc73586ccd463efae9e41f55c7c016fdeb18963d45de913be":
    raise ValueError("APK checksum mismatch")
