#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
base=app/src/main/kotlin/io/github/jqssun/airplay
kotlinc "$base/security/SessionPolicy.kt" "$base/update/VersionPolicy.kt" scripts/StudioPolicyTest.kt -include-runtime -d "$work/test.jar"
java -jar "$work/test.jar"
