#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
base=app/src/main/kotlin/io/github/jqssun/airplay/renderer
kotlinc "$base/AudioConfig.kt" "$base/LatencyPolicy.kt" scripts/LatencyPolicyTest.kt -include-runtime -d "$work/tests.jar"
java -jar "$work/tests.jar"
