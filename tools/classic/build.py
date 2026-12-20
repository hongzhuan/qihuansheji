"""Build both classic variants from the v1.0 APK. No changes to the v1.3.1 files."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
import re
import shutil
from subprocess import run
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

import unlimited
from stability import lifetime
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import bomb_fix
import chest_fix
from build_coexist import BASE_HASH, ROOT, resources

ID = 'com.hongzhuan.qihuansheji'
VARIANTS = {'classic': '奇幻射击·经典修复', 'unlimited': '奇幻射击·无限资源'}


def payload(base, variant, tmp, cecil):
    bullet = bomb_fix.ASSET.relative_to(ROOT).as_posix()
    data = bomb_fix.ASSET.read_bytes()
    bomb_fix.verify(data)
    fixed = chest_fix.DLL.read_bytes()
    chest_fix.verify(fixed)
    if bomb_fix.transform(base.read(bullet)) != data or chest_fix.replace(
            base.read(unlimited.CS), chest_fix.LOG, chest_fix.GROUND) != fixed:
        raise ValueError('Patch does not match base game')
    patches = {bullet: lifetime.patch(data), unlimited.CS: fixed,
               unlimited.UNITY: base.read(unlimited.UNITY)}
    # v1.4 wallet edits use offsets in the original assemblies. Apply them
    # before Cecil rebuilds the method bodies and metadata for either flavor.
    for path, digest in unlimited.INPUT.items():
        if sha256(patches[path]).hexdigest() != digest:
            raise ValueError('Unexpected assembly: ' + path)
    if variant == 'unlimited':
        for path in unlimited.INPUT:
            patches[path] = unlimited.transform(path, patches[path])
    for path in unlimited.INPUT:
        (tmp / Path(path).name).write_bytes(patches[path])
    run(['pwsh', '-NoProfile', '-File', HERE / 'stability/apply.ps1',
         '-Cecil', cecil, '-Work', tmp], check=True)
    for path in unlimited.INPUT:
        patches[path] = (tmp / 'patched' / Path(path).name).read_bytes()
    return patches


def build(args, variant):
    package = ID + '.' + variant
    output = args.out / (variant + '.apk')
    with TemporaryDirectory() as temp, ZipFile(args.base) as game:
        tmp = Path(temp)
        patches = payload(game, variant, tmp, args.cecil)
        res = tmp / 'res'
        shutil.copytree(ROOT / 'res', res)
        strings = res / 'values/strings.xml'
        text, count = re.subn(r'<string name="app_name">[^<]*</string>',
                              f'<string name="app_name">{VARIANTS[variant]}</string>',
                              strings.read_text(encoding='utf-8'))
        if count != 1:
            raise ValueError('Unexpected application label')
        strings.write_text(text, encoding='utf-8')
        manifest = tmp / 'AndroidManifest.xml'
        manifest.write_text((HERE / manifest.name).read_text(encoding='utf-8').replace(
            ID + '.classic', package), encoding='utf-8')
        compiled = tmp / 'res.apk'
        run([args.aapt, 'package', '-f', '-M', manifest, '-S', res, '-I', args.platform,
             '--min-sdk-version', '9', '--target-sdk-version', '24', '--version-name',
             '1.5.0-' + variant, '--version-code', '150', '-F', compiled], check=True)
        ids = resources(args.aapt, args.base)
        if not ids or ids != resources(args.aapt, compiled):
            raise ValueError('Resource IDs changed')
        with ZipFile(compiled) as ui, ZipFile(output, 'x') as apk:
            # AAPT normalizes old drawable-<density> directories to -v4.
            paths = {n.replace('-v4/', '/'): n for n in ui.namelist() if n.startswith('res/')}
            for n in game.namelist():
                if n.startswith('META-INF/'):
                    continue
                # Preserve the original DEX, libs, all images, sounds and raw assets.
                if n in ('AndroidManifest.xml', 'resources.arsc'):
                    data = ui.read(n)
                elif n in patches:
                    data = patches[n]
                else:
                    data = game.read(n)
                apk.writestr(paths.get(n, n), data, compress_type=game.getinfo(n).compress_type)
        with ZipFile(output) as apk:
            if apk.testzip() or any(n.startswith('res/') and n not in apk.namelist()
                                    for n in ui.namelist()):
                raise ValueError('Missing resources or corrupt APK')
        print(f'{variant}: {len(ids)} resource IDs checked. Align and sign {output}')


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    for key in ('base', 'aapt', 'platform', 'out', 'cecil'):
        parser.add_argument('--' + key, type=Path, required=True)
    args = parser.parse_args()
    if sha256(args.base.read_bytes()).hexdigest() != BASE_HASH:
        raise ValueError('Expected unmodified v1.0 release')
    args.out.mkdir(parents=True, exist_ok=True)
    for variant in VARIANTS:
        build(args, variant)
