#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
src=app/src/main/kotlin/io/github/jqssun/airplay/dlna
kotlinc "$src/DlnaProtocol.kt" "$src/DlnaServices.kt" "$src/DlnaServer.kt" "$src/DlnaEvents.kt" scripts/DlnaProtocolTest.kt -include-runtime -d "$work/test.jar"
java -jar "$work/test.jar"
