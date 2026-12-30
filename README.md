# AirBridge 3.2.0 — Miracast firmware integration

Developer: Hamato Yoshi. GPLv3 Android project based on jqssun/android-airplay-server; original credits and licenses retained. This is a source preview, not a stable or hardware-certified release.

## 3.2.0 Miracast firmware integration
Detects Wi-Fi Direct feature and Wi-Fi status; lists launchable system receiver candidates. No root, hidden APIs, new network listener or WFD implementation.

## 3.1.0 Cast Connect preview
Official Cast TV SDK, native playback, MediaSession commands and a configurable browser test sender are included. See `docs/GOOGLE-CAST-3.1.0.md` for registration and verification. Full APK/EXE compilation and Cast interoperability are unverified.

## 3.0.1 validation patch (historical)
See `docs/VALIDATION-3.0.1.md` for changes, reproducible checks, actual build limitations and the hardware test matrix. Run `python scripts/preflight.py` and `bash scripts/test-all.sh` before uploading. Both GitHub workflows run the static preflight.

## What's new
- AirPlay: existing native core, network recovery, PIN, Lite Mode, latency profiles and studio interface retained from earlier versions. No new measurements of CPU, RAM or latency.
- DLNA: redesigned TV transport controls with focus colors, title, elapsed/total time, seek bar and +/-10 second controls. Optional GENA subscriptions and LastChange notifications, with at most 8 subscribers and 300-second leases. Callback HTTP requests restricted to the exact subscribing numeric private IPv4 address; no redirects or DNS. Partial UPnP AV compatibility only; no DLNA certification, playlists, protected media or complete event state coverage. Media HTTP and control remain unauthenticated and unencrypted, trusted LAN only.
- PC Mirror: standalone Windows x64 WinForms source with .NET 8 and NAudio. Manual opt-in whole primary-screen sharing up to 720p/12 FPS; optional experimental 44.1/48 kHz mono/stereo loopback audio, PCM16, no common A/V clock. New ABPC2 mutual HMAC challenge and AES-GCM encrypted records, 128-bit random single-use token; no plaintext fallback or forward secrecy. This custom protocol has not undergone an independent security audit. Use only a trusted LAN. Legacy ABPC1 PowerShell sender is incompatible and removed from this archive.
- Existing Android armeabi-v7a, arm64-v8a, x86_64 build filters remain. Android API minimum is 24 (Android 7.0) to match play-services-cast 23.0.0.
- Separate GitHub Actions workflows for Android APK and Windows x64 EXE. Only APK has a configured tagged release publishing pipeline. Windows artifact is unsigned, not an installer.

## Build both applications (one upload)
1. Upload the contents of this project, including `.github/workflows/apk.yml` and `.github/workflows/windows.yml`, into the root of your existing AirBridge repository. Do not upload the enclosing directory or ZIP. If the old `windows/PC-Mirror.ps1` is present in GitHub, remove it to avoid confusion.
2. Actions → Build AirBridge APK and Build AirBridge Windows EXE. Both run on push to main and can be started manually. Download `AirBridge-3.2.0-universal` and `AirBridge-PC-win-x64` artifacts if successful.
3. Extract APK and EXE. First test AirPlay on both ARM architectures, then test PC and DLNA separately. A debug APK with a different key cannot replace the old APK in place.
4. For Windows use the EXE instructions in `windows/README.md`. For Android DLNA: stop AirPlay, open Devices > DLNA, Start, select AirBridge DLNA in a compatible controller on the same IPv4 subnet. Start with MP4/H.264, MP3 or JPEG.

## Verification and limitations
JVM protocol tests passed: 35 secure PC assertions including 200 authenticated records over loopback, tampering/replay/wrong-code rejection; 4,172 DLNA checks including callback restrictions, subscription operations and title parsing. These do not execute Windows code, Android Activity/AudioTrack or real UPnP event delivery. Android SDK/NDK and .NET SDK are not available in the local validation environment; APK and EXE have NOT been compiled here. No binaries are included. Hardware playback, UI focus, latency, A/V sync and multi-client compatibility remain unverified.

Miracast tools detect possible existing firmware receivers and allow user-confirmed launch; independent WFD sink is NOT implemented. See `docs/MIRACAST-3.2.0.md`. Google Cast Connect preview requires existing Cast infrastructure, an associated App ID and test-device registration. See `docs/GOOGLE-CAST-3.1.0.md`. No independent Chromecast emulation or arbitrary sender compatibility. Historical notes in `CHANGELOG-HISTORY.md` refer to older versions only.

### Постоянный ключ подписи (необязательно для тестовой сборки)
1. Создайте собственный JKS командой `keytool -genkeypair -keystore airbridge-release.jks -alias airbridge -keyalg RSA -keysize 2048 -validity 10000`. Сохраните резервную копию ключа и пароли в безопасном месте. Не загружайте JKS в GitHub.
2. В GitHub Settings → Secrets and variables → Actions добавьте четыре repository secrets: `AIRBRIDGE_KEYSTORE_BASE64` (Base64 всего JKS), `AIRBRIDGE_STORE_PASSWORD`, `AIRBRIDGE_KEY_ALIAS`, `AIRBRIDGE_KEY_PASSWORD`. В PowerShell Base64 можно получить через `[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path airbridge-release.jks)))`.
3. Сборки main будут подписываться этим ключом при его наличии. Старые APK с другой debug-подписью не обновятся поверх установленного приложения; потребуется удалить их один раз, потеряв настройки. Не удаляйте рабочее приложение до получения нового APK.
4. После проверки APK создайте тег `v3.2.0` на нужном коммите. Workflow соберёт подписанный release и опубликует GitHub Release. Для приватного репозитория проверка обновлений без авторизации не сработает.


## Build fix: minSdk 24
This archive preserves version 3.2.0, application ID, ABIs and dependencies. Only the Android minimum API has changed. Android 6.0/API 23 is no longer supported. The native git submodules are not included in this source ZIP. The Ubuntu GitHub Actions workflow restores them using scripts/bootstrap-native.sh before assembling. A local build also requires those sources and a compatible NDK, CMake, Git, shell and make environment for native dependencies; native Windows compilation has not been verified. The SDK package name used by the existing CI workflow is platforms;android-37.0.

Full Linux / WSL2 build instructions: see FULL-BUILD-RU.md and scripts/build-full-linux.sh.
