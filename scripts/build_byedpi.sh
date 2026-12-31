#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:-app/build/generated/byedpiJniLibs}"
BYEDPI_COMMIT="7efde1b1296eaaa187b70e951894dde17527489c"
BYEDPI_REPO="https://github.com/hufrea/byedpi.git"
API_LEVEL=26
ABIS="arm64-v8a armeabi-v7a x86_64"
STRICT_CI="${CI:-${GITHUB_ACTIONS:-${REQUIRE_BYEDPI:-}}}"

mkdir -p "$OUT_DIR"

ALL_READY=1
for abi in $ABIS; do
  if [[ ! -s "$OUT_DIR/$abi/libbyedpi.so" ]]; then
    ALL_READY=0
    break
  fi
done
if [[ "$ALL_READY" -eq 1 ]]; then
  echo "[byedpi] Prebuilt binaries already present in $OUT_DIR"
  exit 0
fi

find_ndk() {
  for d in "${ANDROID_NDK_HOME:-}" "${ANDROID_NDK_ROOT:-}" "${ANDROID_NDK_LATEST_HOME:-}" "${ANDROID_NDK:-}"; do
    if [[ -n "$d" && -d "$d/toolchains/llvm/prebuilt" ]]; then
      echo "$d"
      return 0
    fi
  done
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
  if [[ -d "$sdk/ndk" ]]; then
    local latest
    latest="$(ls -1d "$sdk/ndk"/* 2>/dev/null | sort -V | tail -n 1 || true)"
    if [[ -n "$latest" && -d "$latest/toolchains/llvm/prebuilt" ]]; then
      echo "$latest"
      return 0
    fi
  fi
  return 1
}

NDK="$(find_ndk || true)"
if [[ -z "$NDK" ]]; then
  if [[ -n "$STRICT_CI" ]]; then
    echo "[byedpi] ERROR: Android NDK not found in CI/release build" >&2
    exit 1
  fi
  echo "[byedpi] Android NDK not found (local build without NDK) - skipping native libbyedpi.so"
  exit 0
fi

TOOLCHAIN=""
for host in linux-x86_64 darwin-x86_64 darwin-arm64; do
  if [[ -d "$NDK/toolchains/llvm/prebuilt/$host/bin" ]]; then
    TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$host/bin"
    break
  fi
done
if [[ -z "$TOOLCHAIN" ]]; then
  if [[ -n "$STRICT_CI" ]]; then
    echo "[byedpi] ERROR: LLVM toolchain not found under $NDK" >&2
    exit 1
  fi
  echo "[byedpi] LLVM toolchain not found under $NDK - skipping"
  exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

SRC_DIR="$WORK/src"
mkdir -p "$SRC_DIR"

if command -v git >/dev/null 2>&1; then
  echo "[byedpi] Fetching verified git commit $BYEDPI_COMMIT..."
  git -C "$SRC_DIR" init -q
  git -C "$SRC_DIR" fetch -q --depth 1 "$BYEDPI_REPO" "$BYEDPI_COMMIT"
  git -C "$SRC_DIR" checkout -q --detach FETCH_HEAD
  ACTUAL_COMMIT="$(git -C "$SRC_DIR" rev-parse HEAD)"
  if [[ "$ACTUAL_COMMIT" != "$BYEDPI_COMMIT" ]]; then
    echo "[byedpi] ERROR: Commit mismatch ($ACTUAL_COMMIT != $BYEDPI_COMMIT)" >&2
    exit 1
  fi
  rm -rf "$SRC_DIR/.git"
else
  echo "[byedpi] Downloading archive $BYEDPI_COMMIT..."
  curl -sSfL --retry 3 -o "$WORK/byedpi.tar.gz" "https://github.com/hufrea/byedpi/archive/$BYEDPI_COMMIT.tar.gz"
  if [[ -n "${BYEDPI_TAR_SHA256:-}" ]]; then
    echo "${BYEDPI_TAR_SHA256}  $WORK/byedpi.tar.gz" | sha256sum -c -
  fi
  tar xzf "$WORK/byedpi.tar.gz" -C "$SRC_DIR" --strip-components=1
fi

JOBS="$(nproc 2>/dev/null || echo 4)"
for abi in $ABIS; do
  case "$abi" in
    arm64-v8a) CC_BIN="aarch64-linux-android${API_LEVEL}-clang" ;;
    armeabi-v7a) CC_BIN="armv7a-linux-androideabi${API_LEVEL}-clang" ;;
    x86_64) CC_BIN="x86_64-linux-android${API_LEVEL}-clang" ;;
    *) continue ;;
  esac
  if [[ ! -x "$TOOLCHAIN/$CC_BIN" ]]; then
    echo "[byedpi] Missing compiler $TOOLCHAIN/$CC_BIN" >&2
    exit 1
  fi
  echo "[byedpi] Compiling $abi with $CC_BIN..."
  BUILD_DIR="$WORK/build-$abi"
  cp -a "$SRC_DIR" "$BUILD_DIR"
  make -C "$BUILD_DIR" -j"$JOBS" CC="$TOOLCHAIN/$CC_BIN" CFLAGS="-I. -std=c99 -O2 -fPIE -Wno-unused" LDFLAGS="-pie -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"
  mkdir -p "$OUT_DIR/$abi"
  if [[ -x "$TOOLCHAIN/llvm-strip" ]]; then
    "$TOOLCHAIN/llvm-strip" -o "$OUT_DIR/$abi/libbyedpi.so" "$BUILD_DIR/ciadpi"
  else
    cp "$BUILD_DIR/ciadpi" "$OUT_DIR/$abi/libbyedpi.so"
  fi
  chmod 755 "$OUT_DIR/$abi/libbyedpi.so"
done

ls -lh "$OUT_DIR"/*/libbyedpi.so
