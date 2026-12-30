# Cast protocol research — historical notes

Google Cast: official Cast Connect integrates a native Android TV receiver into the existing Cast infrastructure. Development on sideloaded apps requires registering the test TV in the Cast Developer Console; it does not make arbitrary TVs into a certified Chromecast or automatically make every sender target the app. A separate integration requires the registered receiver application ID, sender app compatibility, and device testing. References: https://developers.google.com/cast/docs/android_tv_receiver and https://developers.google.com/cast/docs/android_tv_receiver/core_features .

Miracast: a separate Wi-Fi Display protocol and receiver negotiation stack, not the current AirPlay/PC Mirror TCP server. The TV's Wi-Fi Direct, firmware, Android permissions and hardware capabilities must be verified before designing a sink. No system-level Miracast support is assumed. A proper sink would require discovery, session negotiation, RTP decoding and interoperability tests. No DRM/HDCP bypass is planned.

Update 3.1.0: a Cast Connect SDK integration and test sender have been added; see `GOOGLE-CAST-3.1.0.md`. Neither real Cast interoperability nor Miracast has been verified.
