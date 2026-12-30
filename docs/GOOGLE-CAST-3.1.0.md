# Google Cast Connect — AirBridge 3.1.0 Preview

## Scope
This adds an official Google Cast SDK Android TV receiver to the existing project, not an independent Chromecast emulator. Android TV must already support Google's Cast infrastructure. The Android package is `io.github.hamato.yoshi.airbridge`. The Cast SDK is loaded defensively and the other modes remain available without a working Cast service. Stop AirPlay before opening Devices > Google Cast. The receiver operates in the foreground only. Remote launch/load intents are delegated to the Google SDK; a MediaSessionCompat and Media3 player handle playback. The preview supports single direct HTTPS video/audio URLs, HLS/MP4/MP3 according to the TV decoder; no queues, DRM, third-party app identities, screen mirroring or Google Home receiver replacement. Initial URL validation is not a network security sandbox. Only cast media you trust. This preview has no independent security review.

## Setup (required, not yet performed)
1. Build the Android APK via the existing GitHub workflow and install it on a Google Cast-enabled Android TV. A Google Play Services installation alone does not prove Cast Connect compatibility.
2. Open https://cast.google.com/publish/ and register a receiver app you control (for testing, follow Google's Styled or Custom Web Receiver instructions). Associate the Android TV package `io.github.hamato.yoshi.airbridge` with that Cast App ID. Follow the console's registration requirements; registration can require a developer fee.
3. Register the test TV's **Cast software serial number**, not the hardware serial. Sideloaded APK testing requires registration; see Google documentation. Keep sender and TV on the same network and enable appropriate local-network permissions.
4. Serve `cast-sender/` on an HTTPS origin you control (e.g. GitHub Pages), or use `python -m http.server 8080 --bind 127.0.0.1` in that directory and open `http://localhost:8080` in Chrome on the same network for local testing. Do not use file://. Enter your registered App ID (not the default media receiver ID or another developer's ID). Click Configure, then the Cast button, select the registered TV, and send a direct HTTPS MP4/HLS URL you are authorized to play. The sender sets androidReceiverCompatible=true. A Web Receiver fallback may open instead; verify that the TV displays the native AirBridge Google Cast screen.
5. Verify native launch, load, autoplay/pause, seek, stop, exit, network failure, invalid URL rejection, recovery, and non-Cast TV behavior. Verify ARM32 and ARM64 build/installation independently. Test AirPlay again after exiting Cast. A sender session connection does not prove that native playback is working.

## Validation
Host-side Kotlin tests validate initial URI and MIME acceptance. Static preflight checks resources, project version, ABIs, workflow files and Gradle wrapper. Node checks test-sender JS syntax. The Cast SDK, APK and Windows EXE have not been compiled in this environment. No Cast App ID or device registration is supplied; no real Cast session has been tested. Verify dependency resolution and SDK minimum Android compatibility in CI; do not override SDK minSdk restrictions. Source preview only. Other modes retain their prior limitations. Miracast is not implemented.

## Official references
- https://developers.google.com/cast/docs/android_tv_receiver
- https://developers.google.com/cast/docs/android_tv_receiver/core_features
- https://developers.google.com/cast/docs/registration
- https://developers.google.com/cast/codelabs/cast-connect-atv
- https://developers.google.com/cast/codelabs/cast-videos-chrome
