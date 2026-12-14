"""Apply or verify the Fantasy Shooter 1.0.2 bomb fix. Python 3, no dependencies."""
import argparse
from hashlib import sha256
from pathlib import Path
import struct

ASSET = Path(__file__).resolve().parents[1] / "assets/bin/Data/792a9a393c08e436dbe0e3a0432fe5bc"
ORIGINAL = "347c162bdddbe5246e6bdc16123487780c6545148d81c60c526399e36580b684"
# 6000003AI -> 10003 / 10094 -> 4020003 / 4020091.
# Include the alternate range entry 2000334, which shares emitter 5000042.
BOMBS = {2000028, 2000334, 2000346, 2000348, 2000350}
BLASTS = {2000093, 2000347, 2000349, 2000351}


def transform(data, reverse=False):
    # Only edit the embedded TextAsset payload, keeping all Unity offsets intact.
    marker = b"\x0a\0\0\0BulletData\0\0"
    start = data.index(marker) + len(marker)
    size, = struct.unpack_from("<I", data, start)
    start += 4
    rows = data[start:start + size].splitlines(keepends=True)
    seen = set()
    for i, row in enumerate(rows):
        fields = row.rstrip(b"\r\n").split(b",")
        if not fields[0].isdigit():
            continue
        key = int(fields[0])
        if key in BOMBS:
            model, old, new = b"ammo031", b"1001055", b"1001024"
        elif key in BLASTS:
            # Set_SkillInfo skips ID 0. Preserve the seven-byte field width.
            model, old, new = b"ammo020", b"1001024", b"0000000"
        else:
            continue
        if reverse:
            old, new = new, old
        if key in seen or len(fields) != 24 or fields[3] != model or fields[23] != old:
            raise ValueError(f"Unexpected BulletData entry {key}")
        seen.add(key)
        prefix, tail = row.rsplit(b",", 1)
        rows[i] = prefix + b"," + new + tail[len(old):]
    if seen != BOMBS | BLASTS:
        raise ValueError("Missing bomb or blast rows")
    return data[:start] + b"".join(rows) + data[start + size:]


def verify(data):
    original = transform(data, reverse=True)
    if sha256(original).hexdigest() != ORIGINAL or transform(original) != data:
        raise ValueError("Asset differs from the expected 1.0.2 patch")
    print("Verified 5 contact damage entries and 4 harmless explosions. All other bytes unchanged.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Patch the original asset in place")
    args = parser.parse_args()
    data = ASSET.read_bytes()
    if args.apply and sha256(data).hexdigest() == ORIGINAL:
        patched = transform(data)
        verify(patched)
        ASSET.write_bytes(patched)
    verify(ASSET.read_bytes())
