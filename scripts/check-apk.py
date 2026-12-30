"""Check universal APK packaging and ELF headers, not runtime behavior."""
import struct
import sys
import zipfile

abis = {'armeabi-v7a': (1, 40), 'arm64-v8a': (2, 183), 'x86_64': (2, 62)}
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None, 'ZIP integrity failure'
    assert 'AndroidManifest.xml' in apk.namelist() and 'classes.dex' in apk.namelist(), 'Missing Android manifest or DEX'
    libs = [p for p in apk.namelist() if p.startswith('lib/') and p.endswith('.so')]
    assert len(libs) == len(set(libs)), 'Duplicate native library paths'
    reference = None
    for abi, (elf_class, machine) in abis.items():
        paths = [p for p in libs if p.startswith('lib/'+abi+'/')]
        names = {p.rsplit('/', 1)[-1] for p in paths}
        assert 'libairplay_native.so' in names, f'Missing AirPlay JNI core: {abi}'
        assert 'libc++_shared.so' in names, f'Missing C++ runtime: {abi}'
        if reference is None:
            reference = names
        else:
            assert names == reference, f'Inconsistent library set for {abi}: {names ^ reference}'
        for p in paths:
            with apk.open(p) as f:
                h = f.read(20)
            assert len(h) == 20 and h[:4] == b'\x7fELF' and h[4] == elf_class and h[5] == 1, f'Invalid ELF class or encoding: {p}'
            assert struct.unpack_from('<H', h, 18)[0] == machine, f'Wrong ELF architecture: {p}'
        print(f'PASS: {abi}: {len(names)} native libraries, including AirPlay JNI core')
