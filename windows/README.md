# AirBridge PC 3.1.0 Preview

The Windows sender is a native WinForms .NET 8 x64 application, not a web app. It is built as a self-contained single-file EXE by `.github/workflows/windows.yml`. For local build on Windows with .NET 8 SDK: `dotnet publish windows/AirBridgePC/AirBridgePC.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -o dist`.

1. On Android TV, stop AirPlay; Devices > PC Mirror > Start. Copy the displayed IPv4 address and 32-hex-character one-time code.
2. Run `AirBridgePC.exe`, enter address/code, choose quality, optionally enable system audio, confirm sharing. The full primary display is shared. Close private windows first.
3. Stop on the PC or TV to end. A new connection requires a fresh code. Keep both devices on a trusted private IPv4 subnet. Do not forward TCP 47831.

ABPC2 mutual challenge authentication and AES-GCM records replace ABPC1 plaintext; no backward compatibility. The token is random (128 bits) and must be kept private; the protocol has not been independently audited and does not provide forward secrecy. Audio captures the default output device using WASAPI loopback, with mono/stereo PCM16 conversion from supported 16-bit PCM or 32-bit float at 44.1/48 kHz; unsupported formats fall back to video only. No microphone, recording, remote control, DRM capture, Miracast or synchronized A/V clock. Frame quality limited to 720p and 12 FPS. Windows compilation and actual capture/audio playback remain untested. EXE is unsigned and not an installer. NAudio is a NuGet dependency; see upstream license at https://github.com/naudio/NAudio.
