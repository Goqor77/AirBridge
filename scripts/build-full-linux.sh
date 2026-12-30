#!/usr/bin/env bash
# Build the original full universal Android APK (Linux / WSL2 x86_64).
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
output="${1:-$root/dist}"
mkdir -p "$output"
output=$(realpath "$output")
log="$output/AirBridge-build-$(date +%Y%m%d-%H%M%S).log"
exec > >(tee "$log") 2>&1
trap 'rc=$?; if ((rc)); then printf "BUILD FAILED (%s). Log: %s\n" "$rc" "$log" >&2; fi' EXIT
[[ $(uname -s) == Linux && $(uname -m) == x86_64 ]] || { echo 'Use Linux x86_64 or WSL2 Ubuntu x86_64.'; exit 1; }
case "$root" in /mnt/[a-zA-Z]/*) echo 'Extract into the Linux home directory, not /mnt/d (native toolchain requires Linux filesystem semantics).'; exit 1;; esac
for cmd in java javac git curl unzip python3 make gcc g++ perl pkg-config sha256sum; do
  command -v "$cmd" >/dev/null || { echo "Missing prerequisite: $cmd"; exit 1; }
done
java -version
# SDK must contain Linux binaries, not the Windows SDK on D:.
export ANDROID_HOME="${AIRBRIDGE_LINUX_SDK:-$HOME/.local/share/airbridge/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.local/share/airbridge/gradle}"
mkdir -p "$ANDROID_HOME" "$GRADLE_USER_HOME"
manager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$manager" ]]; then
  echo '== Downloading Android command-line tools from Google =='
  tmp=$(mktemp -d)
  curl --fail --location --retry 2 --output "$tmp/tools.zip" https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip
  printf '%s  %s\n' '4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583' "$tmp/tools.zip" | sha256sum -c -
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  [[ ! -e "$ANDROID_HOME/cmdline-tools/latest" ]] || { echo 'Existing incomplete SDK tools directory; choose a new AIRBRIDGE_LINUX_SDK path.'; exit 1; }
  mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp"
fi
printf '== Review Android SDK licenses (answer prompts yourself) ==\n'
"$manager" --sdk_root="$ANDROID_HOME" --licenses
"$manager" --sdk_root="$ANDROID_HOME" 'platforms;android-37.0' 'ndk;27.0.12077973' 'cmake;3.22.1' 'build-tools;36.0.0' 'platform-tools'
for p in platforms/android-37.0/android.jar ndk/27.0.12077973/source.properties cmake/3.22.1/bin/cmake build-tools/36.0.0/apksigner; do
  [[ -f "$ANDROID_HOME/$p" ]] || { echo "Missing SDK component: $p"; exit 1; }
done
if [[ -e local.properties ]]; then
  echo 'Existing local.properties could reference a different SDK. Use a clean extracted project (or review/remove that file manually).'; exit 1
fi
# Use the original project's version and source dependencies; do not bypass native components.
python3 scripts/preflight.py
bash scripts/bootstrap-native.sh
printf '== Assemble full universal debug APK ==\n'
bash gradlew :app:assembleDebug --no-daemon --stacktrace
apk="$root/app/build/outputs/apk/debug/app-debug.apk"
[[ -s "$apk" ]] || { echo 'Expected APK missing'; exit 1; }
python3 scripts/check-apk.py "$apk"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs "$apk"
name=AirBridge-3.2.0-universal-debug.apk
cp "$apk" "$output/$name"
(cd "$output" && sha256sum "$name" > "$name.sha256")
printf 'SUCCESS: %s/%s\n' "$output" "$name"
