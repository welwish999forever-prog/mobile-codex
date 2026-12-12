"""Reproduce the runtime inputs of the WelWish Code ARM64 preview."""
from pathlib import Path
import hashlib, zipfile, subprocess, shutil
root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main'
cache = root / 'build/welwish'
cache.mkdir(exist_ok=True,parents=True)
def get(name,url,pin):
    path = cache/name
    if not path.exists():
        subprocess.run(['curl','-fL','--retry','4','--retry-all-errors','-o',str(path),url], check=True)
    h=hashlib.sha256()
    with path.open('rb') as stream:
        for part in iter(lambda:stream.read(1048576),b''): h.update(part)
    if h.hexdigest()!=pin:
        raise ValueError('Integrity failure. Remove '+str(path)+' and retry.')
    return path
base=get('upstream.apk','https://github.com/nokryong/mobile-codex/releases/download/v0.5.2/mobile-codex-0.5.2-arm64.apk','0a26cecf61f864e09c2995ffba709d283642637b38e06d1bc7e1495a9a5d8cbc')
cli=get('cli.tgz','https://registry.npmjs.org/@openai/codex/-/codex-0.177.3-linux-arm64.tgz','b0e25a0111b6302ede307ce9736daa7623c88cfe174dab345d0a94f6840a91dd')
shutil.copyfile(cli, main/'assets/linux/cli.tgz')
with zipfile.ZipFile(base) as archive:
    for entry in archive.namelist():
        if entry.startswith(('assets/devtools/','assets/runtime/')):
            archive.extract(entry,main)
        if entry.startswith('lib/arm64-v8a/') and entry.endswith('.so') and not entry.endswith('/libjingle_peerconnection_so.so'):
            dest=main/'jniLibs/arm64-v8a'/Path(entry).name
            dest.parent.mkdir(exist_ok=True,parents=True)
            with archive.open(entry) as src, dest.open('wb') as out: shutil.copyfileobj(src,out)
