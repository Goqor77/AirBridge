#!/usr/bin/env bash
# Restore exact gitlinks from the original archive, not unpinned upstream HEADs.
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
upstream=https://github.com/jqssun/android-airplay-server.git
revision=a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# This uses upstream Git metadata solely to identify the omitted dependencies.
git init -q "$work"
git -C "$work" fetch --depth=1 "$upstream" "$revision"
git -C "$work" checkout --detach FETCH_HEAD
for name in UxPlay libplist openssl-cmake ffmpeg; do
  path="app/src/main/cpp/third_party/$name"
  sha=$(git -C "$work" ls-tree HEAD -- "$path" | awk '$1=="160000" {print $3}')
  [[ "$sha" =~ ^[0-9a-f]{40}$ ]] || { echo "Missing original gitlink: $path" >&2; exit 1; }
  url=$(git -C "$work" config -f .gitmodules --get "submodule.$path.url")
  if [[ -e "$root/$path/.git" ]]; then
    [[ $(git -C "$root/$path" rev-parse HEAD) == "$sha" ]] || { echo "Wrong revision in $path; refusing to overwrite" >&2; exit 1; }
  else
    mkdir -p "$root/$path"
    [[ -z $(ls -A "$root/$path") ]] || { echo "Nonempty directory: $path" >&2; exit 1; }
    git init -q "$root/$path"
    git -C "$root/$path" remote add origin "$url"
    git -C "$root/$path" fetch --depth=1 origin "$sha"
    git -C "$root/$path" checkout --detach FETCH_HEAD
  fi
  git -C "$root/$path" submodule update --init --recursive
  printf '%s %s\n' "$name" "$sha"
done
