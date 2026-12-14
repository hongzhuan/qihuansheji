"""Build unsigned read-only probe with JDK 17, SDK 34 and Shizuku API 13.1.5."""
from pathlib import Path
from subprocess import run
from zipfile import ZipFile
from tempfile import TemporaryDirectory
import os, argparse

here=Path(__file__).resolve().parent
parser=argparse.ArgumentParser()
for name in ('platform','build-tools','aars','out'):
    parser.add_argument('--'+name,type=Path,required=True)
a=parser.parse_args()
with TemporaryDirectory() as tmp:
    root=Path(tmp)
    jars=[]
    for name in ('api','aidl','provider','shared'):
        jar=root/(name+'.jar')
        with ZipFile(a.aars/(name+'.aar')) as z:
            jar.write_bytes(z.read('classes.jar'))
        jars.append(jar)
    cp=os.pathsep.join(map(str,[a.platform,*jars]))
    run(['javac','-encoding','UTF-8','--release','8','-cp',cp,'-d',root,
         here/'Main.java',here/'ReaderService.java'],check=True)
    run(['java','-cp',a.build_tools/'lib/d8.jar','com.android.tools.r8.D8',
         '--min-api','30','--lib',a.platform,'--output',root,*jars,*root.rglob('*.class')],check=True)
    run([a.build_tools/('aapt.exe' if os.name=='nt' else 'aapt'),'package',
         '-f','-M',here/'AndroidManifest.xml','-I',a.platform,'-F',a.out],check=True)
    with ZipFile(a.out,'a') as out:
        out.write(root/'classes.dex','classes.dex')
