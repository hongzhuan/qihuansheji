"""Compare a v1.5 release candidate to its matching published v1.4 APK."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
from struct import unpack_from
from zipfile import ZipFile

V14 = {
    'classic': '4f328e7d47ebc63407018a3962597d0b8255d4484a33c80911e4912205c8564c',
    'unlimited': '848174bb9415957d1c0ca12c30404b3d6edb63e15419f6ca9e2c40c70b7cb3a2',
}
ASSET = 'assets/bin/Data/792a9a393c08e436dbe0e3a0432fe5bc'
EXPECTED = {
    ASSET, 'AndroidManifest.xml', 'assets/bin/Data/Managed/Assembly-CSharp.dll',
    'assets/bin/Data/Managed/Assembly-UnityScript.dll',
}


def check_bullets(before, after):
    marker = b'\x0a\0\0\0BulletData\0\0'
    start = before.index(marker) + len(marker)
    size, = unpack_from('<I', before, start)
    start += 4
    end = start + size
    if (before[:start], before[end:]) != (after[:start], after[end:]):
        raise ValueError('Changes outside BulletData')
    targets = {2000090, 2000101, 2000106, 2000111, 2000118, 2000294, 2000295,
               2000296, 2000297, 2000298, 2000299, 2000300, 2000347, 2000349,
               2000351, 2000519, 2000555, 2000557, 2000662}
    rows = before[start:end].splitlines(keepends=True)
    updated = after[start:end].splitlines(keepends=True)
    if len(rows) != len(updated):
        raise ValueError('Bullet count changed')
    for old, new in zip(rows, updated):
        if old == new:
            continue
        a, b = old.split(b','), new.split(b',')
        key = int(a[0])
        targets.remove(key)
        # Only disappearance mode and time may change. This includes checking
        # the skill IDs moved by v1.2, and both original timed control bullets.
        if (a[:12] != b[:12] or a[14:] != b[14:] or a[12] != b'3'
                or b[12:14] != [b'4', b'1' if key == 2000118 else b'3']):
            raise ValueError(f'Unexpected edit to bullet {key}')
    if targets:
        raise ValueError(f'Missing fixes: {targets}')


def check_apk(previous, current, variant):
    if sha256(previous.read_bytes()).hexdigest() != V14[variant]:
        raise ValueError('Expected the matching signed v1.4 release')
    with ZipFile(previous) as old, ZipFile(current) as new:
        def entries(apk):
            return sorted(n for n in apk.namelist() if not n.startswith('META-INF/'))

        files = entries(old)
        if new.testzip() or files != entries(new) or len(files) != len(set(files)):
            raise ValueError('Invalid archive or unexpected files')
        changed = {n for n in files if old.read(n) != new.read(n)}
        if changed != EXPECTED:
            raise ValueError(f'Unexpected changes: {changed ^ EXPECTED}')
        check_bullets(old.read(ASSET), new.read(ASSET))
        for path in EXPECTED:
            if path.endswith('.dll') and b'QHProbe' in new.read(path):
                raise ValueError('Unexpected diagnostics in game code')
        print(f'PASS {variant}: {len(files)} payload entries, 4 changed, 19 timers')


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('--previous', required=True, type=Path)
    parser.add_argument('--apk', required=True, type=Path)
    parser.add_argument('--variant', required=True, choices=V14)
    args = parser.parse_args()
    check_apk(args.previous, args.apk, args.variant)
