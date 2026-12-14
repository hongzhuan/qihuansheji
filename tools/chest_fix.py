"""Ground NPC chests for Fantasy Shooter 1.0.2. Check by default, --apply to patch."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path

DLL = Path(__file__).resolve().parents[1] / "assets/bin/Data/Managed/Assembly-CSharp.dll"
ORIGINAL = "696bcdeb800e19587fe39b13b857e2c4903c6d47b477cc32dc1c7b8eeda9eefa"
OFFSET = 0x30250 + 12  # NPCDropManager.Drop(Vector3), first IL instruction
LOG = bytes.fromhex("72 ff240070 28 6500000a")  # ldstr; call print
# ldarga.s 1; ldc.i4.0; conv.r4; stfld UnityEngine.Vector3::y; nop
# Argument 1 is a by-value copy. Every DropInit branch uses it. As in
# EnemyDebutMove and Emitter_Spray, the arena floor is y=0.
GROUND = bytes.fromhex("0f01 16 6b 7d 7c00000a 00")


def replace(data, before, after):
    if len(before) != len(after) or data[OFFSET:OFFSET + len(before)] != before:
        raise ValueError("Unexpected NPCDropManager.Drop instructions")
    return data[:OFFSET] + after + data[OFFSET + len(before):]


def verify(data):
    original = replace(data, GROUND, LOG)
    if sha256(original).hexdigest() != ORIGINAL:
        raise ValueError("Not the expected 1.0.2 assembly")


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    data = DLL.read_bytes()
    if args.apply and sha256(data).hexdigest() == ORIGINAL:
        patched = replace(data, LOG, GROUND)
        verify(patched)
        DLL.write_bytes(patched)
    verify(DLL.read_bytes())
    print("Verified NPC chest height patch. All other assembly bytes unchanged.")
