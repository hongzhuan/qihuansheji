"""Fix only the animation-only bullets confirmed to have no default clip."""
from struct import unpack_from


# The three affected prefabs lack a default animation. Use the existing
# MYTIME -> GoDie -> DeleteObj path, including any on-death emitters.
MODELS = {
    b'ammo020': (2000090, 2000106, 2000118, 2000347, 2000349, 2000351,
                 2000519, 2000555, 2000557, 2000662),
    b'ammo034': (2000101, *range(2000294, 2000301)),
    b'ammo035': (2000111,),
}
TARGETS = {key: model for model, keys in MODELS.items() for key in keys}


def patch(data):
    marker = b'\x0a\0\0\0BulletData\0\0'
    start = data.index(marker) + len(marker)
    size, = unpack_from('<I', data, start)
    start += 4
    rows = data[start:start + size].splitlines(keepends=True)
    remaining = TARGETS.copy()
    for index, row in enumerate(rows):
        fields = row.split(b',')
        if not fields[0].isdigit() or int(fields[0]) not in TARGETS:
            continue
        key = int(fields[0])
        # Preserve the configured one-second lifetime. Use the same three
        # seconds as ammo020 entries 2000093/2000132 where the timer was zero.
        old = b'1' if key == 2000118 else b'0'
        if (len(fields) != 24 or fields[3] != remaining.pop(key, None)
                or fields[12:14] != [b'3', old]):
            raise ValueError(f'Unexpected lifetime configuration for {key}')
        fields[12:14] = [b'4', b'1' if old == b'1' else b'3']
        rows[index] = b','.join(fields)
    payload = b''.join(rows)
    if remaining or len(payload) != size:
        raise ValueError(f'Invalid BulletData length or missing bullets: {remaining}')
    return data[:start] + payload + data[start + size:]
