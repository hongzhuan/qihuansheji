"""Build an unsigned coexistence APK from the verified v1.0 release and repository patches."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
BASE_HASH = '4e3e07dbf819fe96db5ff9c18491c43b1b4903ad8b4f584929a1bc5fefdc6b59'
CHANGED = {'assets/bin/Data/792a9a393c08e436dbe0e3a0432fe5bc',
           'assets/bin/Data/Managed/Assembly-CSharp.dll'}


def resources(aapt, apk):
    dump = subprocess.check_output([aapt, 'dump', 'resources', apk])
    return set(re.findall(rb'spec resource (0x[0-9a-f]+) [^:]+:([^:]+):', dump))


def build(args):
    if sha256(args.base.read_bytes()).hexdigest() != BASE_HASH:
        raise ValueError('Expected the unmodified v1.0 release APK')
    for script in ('bomb_fix.py', 'chest_fix.py'):
        subprocess.run([sys.executable, ROOT / 'tools' / script], check=True)
    config = (ROOT / 'apktool.yml').read_text(encoding='utf-8')
    values = dict(re.findall(r'^  (\w+): (\S+)', config, re.M))
    with tempfile.TemporaryDirectory() as temp:
        res = Path(temp) / 'res.apk'
        subprocess.run([args.aapt, 'package', '-f', '-M', ROOT / 'AndroidManifest.xml',
                        '-S', ROOT / 'res', '-I', args.platform,
                        '--min-sdk-version', values['minSdkVersion'],
                        '--target-sdk-version', values['targetSdkVersion'],
                        '--version-code', values['versionCode'],
                        '--version-name', values['versionName'], '-F', res], check=True)
        ids = resources(args.aapt, args.base)
        if not ids or ids != resources(args.aapt, res):
            raise ValueError('Resource IDs changed, original DEX may not be compatible')
        with ZipFile(args.base) as old, ZipFile(res) as compiled, ZipFile(args.out, 'x') as out:
            for name in old.namelist():
                if name.startswith(('META-INF/', 'res/')) or name in compiled.namelist():
                    continue
                data = (ROOT/name).read_bytes() if name in CHANGED else old.read(name)
                out.writestr(name, data, compress_type=old.getinfo(name).compress_type)
            for item in compiled.infolist():
                out.writestr(item.filename, compiled.read(item), compress_type=item.compress_type)
    print('Verified', len(ids), 'resource IDs. Align and sign', args.out)


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    for name in ('base', 'aapt', 'platform', 'out'):
        parser.add_argument('--' + name, required=True, type=Path)
    build(parser.parse_args())
