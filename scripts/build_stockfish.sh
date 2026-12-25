#!/usr/bin/env bash
set -euo pipefail

# Reproducible build script for Stockfish arm64-v8a binaries:
#   1. libstockfish_lite.so  — Stockfish 18 patched for small-net-only (~4-5 MB, bundled in APK)
#   2. libstockfish_full.so  — Stockfish 19 with -DNNUE_EMBEDDING_OFF (~1-2 MB, loads downloaded NNUE)
#
# Requires Android NDK r27c+ (recommended r28c).
#
# Usage:
#   ANDROID_NDK_HOME=~/Android/Sdk/ndk/28.2.13676358 ./scripts/build_stockfish.sh

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
STOCKFISH_LITE_DIR="${STOCKFISH_LITE_DIR:-/tmp/stockfish-18-lite-build}"
STOCKFISH_FULL_DIR="${STOCKFISH_FULL_DIR:-/tmp/stockfish-19-full-build}"
STOCKFISH_LITE_TAG="sf_18"
STOCKFISH_FULL_TAG="sf_19"

NDK_DIR="${ANDROID_NDK_HOME:-$HOME/Android/Sdk/ndk/28.2.13676358}"
TOOLCHAIN_BIN="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin"
API_LEVEL="${ANDROID_API_LEVEL:-26}"
OUT_DIR="$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a"
STRIP_BIN="$TOOLCHAIN_BIN/llvm-strip"

if [[ ! -d "$TOOLCHAIN_BIN" ]]; then
  echo "Error: NDK toolchain not found at $TOOLCHAIN_BIN" >&2
  exit 1
fi

export PATH="$TOOLCHAIN_BIN:$PATH"
mkdir -p "$OUT_DIR"

# --- 1. Build Lite (Stockfish 18, small NNUE embedded) ---
if [[ ! -d "$STOCKFISH_LITE_DIR/.git" ]]; then
  git clone --depth 1 --branch "$STOCKFISH_LITE_TAG" https://github.com/official-stockfish/Stockfish.git "$STOCKFISH_LITE_DIR"
fi

python3 "$SCRIPT_DIR/patch_sf_lite.py" "$STOCKFISH_LITE_DIR"

make -C "$STOCKFISH_LITE_DIR/src" net
make -C "$STOCKFISH_LITE_DIR/src" -j"$(nproc)" build \
  ARCH=armv8 \
  COMP=ndk \
  COMPCXX="aarch64-linux-android${API_LEVEL}-clang++" \
  EXTRALDFLAGS="-static-libstdc++ -Wl,-z,max-page-size=16384"

cp "$STOCKFISH_LITE_DIR/src/stockfish" "$OUT_DIR/libstockfish_lite.so"
"$STRIP_BIN" "$OUT_DIR/libstockfish_lite.so"

# --- 2. Build Full (Stockfish 19, NNUE embedding OFF — downloads nn-1a298aa575a0.nnue at runtime) ---
if [[ ! -d "$STOCKFISH_FULL_DIR/.git" ]]; then
  git clone --depth 1 --branch "$STOCKFISH_FULL_TAG" https://github.com/official-stockfish/Stockfish.git "$STOCKFISH_FULL_DIR"
fi

make -C "$STOCKFISH_FULL_DIR/src" objclean
make -C "$STOCKFISH_FULL_DIR/src" -j"$(nproc)" all \
  ARCH=armv8 \
  COMP=ndk \
  COMPCXX="aarch64-linux-android${API_LEVEL}-clang++" \
  EXTRACXXFLAGS="-DNNUE_EMBEDDING_OFF" \
  EXTRALDFLAGS="-static-libstdc++ -Wl,-z,max-page-size=16384"

cp "$STOCKFISH_FULL_DIR/src/stockfish" "$OUT_DIR/libstockfish_full.so"
"$STRIP_BIN" "$OUT_DIR/libstockfish_full.so"

# Remove legacy bundled 139 MB single binary if present
rm -f "$OUT_DIR/libstockfish.so"

ls -lh "$OUT_DIR"
echo "Installed libstockfish_lite.so and libstockfish_full.so to $OUT_DIR"
