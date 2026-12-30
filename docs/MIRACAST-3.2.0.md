# Miracast firmware integration (3.2.0)

AirBridge does not advertise a WFD sink, accept RTSP/RTP, decode Miracast or provide independent Wi-Fi Display. Android's `setWfdInfo` and `setMiracastMode` are privileged system APIs requiring CONFIGURE_WIFI_DISPLAY. A normal APK cannot rely on those APIs. Wi-Fi Direct support alone is insufficient. Sources: https://android.googlesource.com/platform/packages/modules/Wifi/+/refs/heads/master/framework/java/android/net/wifi/p2p/WifiP2pManager.java and https://developer.android.com/reference/android/net/wifi/p2p/WifiP2pManager .

## Try on TV
1. Stop AirPlay, open Devices > Miracast tools.
2. Check Wi-Fi Direct feature and Wi-Fi status; enable Wi-Fi via system settings if needed.
3. Open a likely receiver (e.g. a firmware app labeled Miracast or Wi-Fi Display Sink). Candidates are heuristics; even an app called Wireless Display may be a sender, not a receiver. If necessary show all launchable system apps. Only exported, enabled, permitted system launcher activities are listed; inaccessible or non-launcher receivers may not appear. No receiver is automatically started.
4. If the firmware shows receiver mode, use Win+K on a Miracast-compatible Windows PC or Smart View on a compatible Android device. Confirm the connection on the television. Test both audio and video. Return to AirBridge when finished.
5. If no firmware receiver is available, this build cannot add Miracast. Use AirBridge PC Mirror for Windows or other existing modes. No root, ADB, or firmware changes are required by this implementation.

## Future standalone sink
Requires platform/vendor support for WFD advertising and group negotiation, RTSP session state machine, RTP/RTCP and MPEG-TS demux, H.264/audio decoding, security and interoperability testing. HDCP-protected content is out of scope. This build does not implement these pieces.

Host-side policy tests cover candidate recognition and eligible activity filtering, not Android integration, Wi-Fi Direct connections or video reception. Test APK on YNDX00092 and Skyworth before claiming compatibility.
