#!/usr/bin/env bash
#
# Rebuilds app/src/main/assets/www/repl from the engine pinned in
# engine-commit.txt. The three files it writes are build outputs and are
# committed on purpose: the APK must be buildable with nothing but the Android
# SDK, and a reviewer must be able to see which engine a release carries.
#
#   tools/build_web_repl.sh                 # the pinned commit
#   ENGINE_COMMIT=<sha> tools/build_web_repl.sh
#
# Requirements: git, cmake, ninja and an Emscripten SDK (`EMSDK`, default
# `$HOME/emsdk`) with the version the engine's docs/web-repl.md pins.

set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(dirname "$here")"
commit="${ENGINE_COMMIT:-$(tr -d '[:space:]' <"$root/engine-commit.txt")}"
repo="${ENGINE_REPO:-https://github.com/oskel-lang/Oskel.git}"
emsdk="${EMSDK:-$HOME/emsdk}"
work="${WORK:-$(mktemp -d)}"

echo "engine: $repo @ $commit"
mkdir -p "$work/engine"
if [ ! -d "$work/engine/.git" ]; then
  git -C "$work/engine" init -q
  git -C "$work/engine" remote add origin "$repo"
fi
if ! git -C "$work/engine" fetch -q --depth 1 origin "$commit"; then
  echo "shallow fetch of $commit failed; falling back to a full clone" >&2
  git -C "$work/engine" fetch -q origin
fi
git -C "$work/engine" checkout -q "$commit" 2>/dev/null ||
  git -C "$work/engine" checkout -q FETCH_HEAD

# emsdk_env.sh is not written for `set -u`.
set +u
# shellcheck disable=SC1091
source "$emsdk/emsdk_env.sh" >/dev/null
set -u

emcmake cmake -S "$work/engine" -B "$work/build" -G Ninja \
  -DCMAKE_BUILD_TYPE=Release -DOSKEL_WEB_REPL=ON
cmake --build "$work/build" -j"$(nproc 2>/dev/null || echo 4)"

install -m 644 \
  "$work/build/oskel_repl.js" \
  "$work/build/oskel_repl.wasm" \
  "$work/build/oskel_repl.data" \
  "$root/app/src/main/assets/www/repl/"

echo "assets: $(du -sh "$root/app/src/main/assets/www/repl" | cut -f1) in app/src/main/assets/www/repl"
