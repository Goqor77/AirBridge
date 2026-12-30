#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
kotlinc app/src/main/kotlin/io/github/jqssun/airplay/pc/{PcProtocol,SecurePc}.kt scripts/SecurePcTest.kt -include-runtime -d "$work/test.jar"
java -jar "$work/test.jar"
