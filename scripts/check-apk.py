"""Check packaging only; does not establish runtime compatibility."""
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    libs = [p for p in apk.namelist() if p.startswith('lib/') and p.endswith('.so')]
    assert libs, 'No native libraries'
    for abi in ('armeabi-v7a', 'arm64-v8a', 'x86_64'):
        names = {p.split('/')[-1] for p in libs if p.startswith('lib/'+abi+'/')}
        assert names, f'Missing native libraries: {abi}'
        if abi == 'armeabi-v7a': reference = names
        else: assert names == reference, f'Inconsistent library set for {abi}: {names ^ reference}'
    print('PASS: universal APK includes equal native library sets for all three ABIs')
