"""Optional, length-preserving IL edits for the offline 1.0.2 unlimited flavor only."""
from hashlib import sha256
from struct import pack

UNITY = 'assets/bin/Data/Managed/Assembly-UnityScript.dll'
CS = 'assets/bin/Data/Managed/Assembly-CSharp.dll'
# CS is the chest-fixed version. Never apply this to a different build.
INPUT = {UNITY: '941d95e0928af0d5f3e2debb68a28de88da4de01726098ef4108f694fd99c353',
         CS: '6e9ceb4186650a551eb5282e98f4c7ead6b10cb3bb0ac8296f237e76abff7f64'}
BALANCE = 9_999_999
COINS = 999_999
CHIPS = 9_999


def edits(name):
    def fixed(value):
        return b'\x20' + pack('<i', value)  # ldc.i4

    if name == UNITY:
        # SAVEDATA.Show_me_gold and showMeKill. Both are called at first
        # initialization, on awards and on normal-balance debits. Leave the
        # game's save/load, mirrored values and per-round statistics intact.
        yield 0xc89a, bytes.fromhex('02 7b11020004 03 58'), fixed(BALANCE)
        yield 0xc8ee, bytes.fromhex('7e21020004 7b12020004 02 58'), fixed(BALANCE)
        # SendToJavaScript.GetGold used by the wheel read only the IAP portion.
        for at in (0x4788c + 0x15, 0x4788c + 0x29):
            yield at, bytes.fromhex('7b10020004'), bytes.fromhex('6f9e010006')  # AllGold()
        # TouchProcess_Play_Device: keep the equipped active item's count and
        # require >=1 before use. No free use on an empty slot or disabled map.
        yield 0x39888 + 0x96, b'\x17\x59', b'\x16\x59'  # subtract zero
        yield 0x39888 + 0xaf, b'\x16\x3c', b'\x17\x3c'  # bge
        # LobbyRole.SelectRole and UnLock: preview and eligibility.
        reads = {
            '72cc2a0070': (CHIPS, (0x1c5e7, 0x1c632, 0x1ce21)),
            '72522b0070': (CHIPS, (0x1c791, 0x1c7b6, 0x1c7ed, 0x1c824, 0x1cebe)),
        }
        get_int, set_int = '288f01000a', '289001000a'
        # LobbyRole.UnLock, MagicHero and MagicSuperHero.
        debits = (0x1ce5c, 0x1cefe, 0x47da4, 0x47ea8)
    elif name == CS:
        # MapWindowController.Buy, lobby/stage labels, LuckySpinManager,
        # StageManager chip exchanges and LobbyMenuManager.PurchaseButtonDown.
        reads = {
            '72f9080070': (COINS, (0x1ba7, 0x2f184, 0x2f1bc, 0x2f804,
                                   0x2fe97, 0x30aec, 0x30b50)),
            '72e3220070': (CHIPS, (0x2f503, 0x2f821)),
            '7213230070': (CHIPS, (0x2f5f8, 0x2f83e)),
        }
        get_int, set_int = '285b00000a', '287100000a'
        # Map unlock, both awakening currencies, fantasy wheel.
        debits = (0x1be6, 0x2f543, 0x2f63c, 0x2feb3)
    else:
        raise ValueError(name)
    # Only expose the virtual wallet in spending and display paths. Actual
    # rewards, drop probabilities, awakening levels and spin counts stay real.
    for key, (value, positions) in reads.items():
        for at in positions:
            yield at, bytes.fromhex(key + get_int), fixed(value)
    for at in debits:
        yield at, bytes.fromhex(set_int), b'\x26\x26'  # pop amount and key


def transform(name, original):
    if sha256(original).hexdigest() != INPUT[name]:
        raise ValueError('Unexpected assembly: ' + name)
    result = bytearray(original)
    end = 0
    for at, before, after in sorted(edits(name)):
        end_next = at + len(before)
        if at < end or result[at:end_next] != before or len(after) > len(before):
            raise ValueError(f'Unexpected instructions in {name} at {at:#x}')
        result[at:end_next] = after.ljust(len(before), b'\0')  # nop padding
        end = end_next
    return bytes(result)
