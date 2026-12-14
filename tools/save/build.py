"""Build both unsigned APKs. JDK 17, Android SDK 34 and four Shizuku 13.1.5 AARs."""
from pathlib import Path
from zipfile import ZipFile
from subprocess import run
from tempfile import TemporaryDirectory
import os, argparse, sys

here=Path(__file__).resolve().parent
parser=argparse.ArgumentParser()
for name in ('platform','build-tools','aars','base','out'):
    parser.add_argument('--'+name,type=Path,required=True)
args=parser.parse_args()
args.out.mkdir(parents=True,exist_ok=True)
aapt=args.build_tools/('aapt.exe' if os.name=='nt' else 'aapt')
def build(game):
    with TemporaryDirectory() as tmp:
        root=Path(tmp)
        jars=[]
        sources=['Page','Save']
        output=args.out/('game.apk' if game else 'assistant.apk')
        if game:
            sources+=['Local','Snapshots','Vault']
            raw=root/'original.apk'
            run([sys.executable,here.parent/'build_coexist.py','--base',args.base,
                 '--platform',args.platform,'--aapt',aapt,'--out',raw],check=True)
            with ZipFile(raw) as z:
                z.extract('classes.dex',root)
            extra=[root/'classes.dex']
        else:
            sources+=['Main','ReaderService']
            for name in ('api','aidl','provider','shared'):
                jar=root/(name+'.jar')
                with ZipFile(args.aars/(name+'.aar')) as z:
                    jar.write_bytes(z.read('classes.jar'))
                jars.append(jar)
            extra=jars
        cp=os.pathsep.join(map(str,[args.platform,*jars]))
        run(['javac','-encoding','UTF-8','--release','8','-cp',cp,'-d',root,
             *[here/(s+'.java') for s in sources]],check=True)
        dex=root/'dex'
        dex.mkdir()
        run(['java','-cp',args.build_tools/'lib/d8.jar','com.android.tools.r8.D8',
             '--min-api','19' if game else '30','--lib',args.platform,'--output',dex,
             *extra,*root.rglob('*.class')],check=True)
        if (dex/'classes2.dex').exists():
            raise ValueError('Expected a single DEX')
        if game:
            with ZipFile(raw) as src, ZipFile(output,'w') as apk:
                for entry in src.infolist():
                    if entry.filename!='classes.dex':
                        apk.writestr(entry,src.read(entry))
        else:
            run([aapt,'package','-f','-M',here/'AndroidManifest.xml','-I',args.platform,'-F',output],check=True)
        with ZipFile(output,'a') as apk:
            apk.write(dex/'classes.dex','classes.dex',compress_type=8)
build(True)
build(False)
