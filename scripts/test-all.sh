#!/usr/bin/env bash
# Host-side Kotlin checks; Android and .NET integration require their SDKs.
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
base=app/src/main/kotlin/io/github/jqssun/airplay
kotlinc "$base/discovery/DiscoveryPolicy.kt" "$base/renderer/AudioConfig.kt" "$base/renderer/LatencyPolicy.kt" \
  "$base/performance/PerformancePolicy.kt" "$base/pc/PcProtocol.kt" "$base/pc/SecurePc.kt" \
  "$base/dlna/DlnaProtocol.kt" "$base/dlna/DlnaServices.kt" "$base/dlna/DlnaServer.kt" "$base/dlna/DlnaEvents.kt" \
  "$base/miracast/MiracastPolicy.kt" "$base/castconnect/CastMediaPolicy.kt" "$base/security/SessionPolicy.kt" "$base/update/VersionPolicy.kt" scripts/*Test.kt -include-runtime -d "$work/tests.jar"
for test in io.github.jqssun.airplay.discovery.DiscoveryPolicyTestKt io.github.jqssun.airplay.dlna.DlnaProtocolTestKt LatencyPolicyTestKt io.github.jqssun.airplay.pc.PcProtocolTestKt PerformancePolicyTestKt io.github.jqssun.airplay.pc.SecurePcTestKt StudioPolicyTestKt CastMediaPolicyTestKt MiracastPolicyTestKt; do
  java -cp "$work/tests.jar" "$test"
done
