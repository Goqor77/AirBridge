#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
kotlinc app/src/main/kotlin/io/github/jqssun/airplay/performance/PerformancePolicy.kt scripts/PerformancePolicyTest.kt -include-runtime -d "$work/tests.jar"
java -jar "$work/tests.jar"
