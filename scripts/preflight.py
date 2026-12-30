"""Dependency-free source checks. Does not replace APK/EXE compilation."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
import zipfile

root = Path(__file__).resolve().parents[1]
app = root / 'app/src/main'
res = app / 'res'
xmls = sorted(app.rglob('*.xml'))
for p in xmls:
    ET.parse(p)
print(f'PASS: {len(xmls)} Android XML files parse')
base = {n.attrib['name'] for p in (res/'values').glob('*.xml') for n in ET.parse(p).getroot() if n.tag == 'string'}
used = set()
for p in app.rglob('*.kt'):
    used.update(re.findall(r'(?<!android\.)\bR\.string\.([a-zA-Z0-9_]+)',p.read_text(encoding='utf-8')))
assert used <= base, f'Missing default strings: {used-base}'
for locale in ('ru', 'hy'):
    path=res/f'values-{locale}'
    local={n.attrib['name'] for p in path.glob('*.xml') for n in ET.parse(p).getroot() if n.tag=='string'}
    assert local and local <= base, f'Invalid {locale} strings: {local-base}'
    print(f'PASS: {locale}: {len(local)} translated string keys ({len(base-local)} default fallbacks)')
print(f'PASS: {len(used)} referenced default string IDs exist')
gradle = (root/'app/build.gradle.kts').read_text()
version = re.search(r'versionName\s*=\s*"([\d.]+)"',gradle).group(1)
assert all(f'"{abi}"' in gradle for abi in ('armeabi-v7a','arm64-v8a','x86_64'))
csproj=ET.parse(root/'windows/AirBridgePC/AirBridgePC.csproj').getroot()
assert csproj.findtext('.//Version') == version, 'Android and Windows version mismatch'
for name in ('apk.yml','windows.yml'):
    text=(root/'.github/workflows'/name).read_text()
    assert 'workflow_dispatch:' in text and 'actions/upload-artifact@' in text
with zipfile.ZipFile(root/'gradle/wrapper/gradle-wrapper.jar') as jar:
    assert jar.testzip() is None
    assert 'org/gradle/wrapper/GradleWrapperMain.class' in jar.namelist()
print(f'PASS: version {version}, ABI configuration, workflow presence and Gradle wrapper integrity')
