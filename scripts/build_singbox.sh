#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:-app/build/generated/singboxJniLibs}"
SINGBOX_TAG="v1.12.14"
SINGBOX_REPO="https://github.com/SagerNet/sing-box.git"
ABIS="arm64-v8a armeabi-v7a x86_64"
STRICT_CI="${CI:-${GITHUB_ACTIONS:-${REQUIRE_SINGBOX:-}}}"

mkdir -p "$OUT_DIR"

ALL_READY=1
for abi in $ABIS; do
  if [[ ! -s "$OUT_DIR/$abi/libsingbox.so" ]]; then
    ALL_READY=0
    break
  fi
done
if [[ "$ALL_READY" -eq 1 ]]; then
  echo "[sing-box] Prebuilt binaries already present in $OUT_DIR"
  exit 0
fi

if ! command -v go >/dev/null 2>&1; then
  if [[ -n "$STRICT_CI" ]]; then
    echo "[sing-box] ERROR: Go compiler not found in CI/release build" >&2
    exit 1
  fi
  echo "[sing-box] Go not found (local build) - skipping native libsingbox.so"
  exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

SRC_DIR="$WORK/src"
mkdir -p "$SRC_DIR"

if [[ -n "${SINGBOX_TAR_SHA256:-}" ]]; then
  echo "[sing-box] Downloading source archive $SINGBOX_TAG with SHA-256 verification..."
  curl -sSfL --retry 3 -o "$WORK/singbox.tar.gz" "https://github.com/SagerNet/sing-box/archive/refs/tags/${SINGBOX_TAG}.tar.gz"
  echo "${SINGBOX_TAR_SHA256}  $WORK/singbox.tar.gz" | sha256sum -c -
  tar xzf "$WORK/singbox.tar.gz" -C "$SRC_DIR" --strip-components=1
elif command -v git >/dev/null 2>&1; then
  echo "[sing-box] Fetching verified git tag $SINGBOX_TAG..."
  git -C "$SRC_DIR" init -q
  git -C "$SRC_DIR" fetch -q --depth 1 "$SINGBOX_REPO" "refs/tags/${SINGBOX_TAG}"
  git -C "$SRC_DIR" checkout -q --detach FETCH_HEAD
  if [[ -n "${SINGBOX_COMMIT:-}" ]]; then
    ACTUAL_COMMIT="$(git -C "$SRC_DIR" rev-parse HEAD)"
    if [[ "$ACTUAL_COMMIT" != "$SINGBOX_COMMIT" ]]; then
      echo "[sing-box] ERROR: Commit mismatch ($ACTUAL_COMMIT != $SINGBOX_COMMIT)" >&2
      exit 1
    fi
  fi
else
  echo "[sing-box] ERROR: git not available and SINGBOX_TAR_SHA256 not set" >&2
  exit 1
fi

BUILD_TAGS="with_quic,with_utls"
LDFLAGS="-s -w -buildid="

for abi in $ABIS; do
  mkdir -p "$OUT_DIR/$abi"
  case "$abi" in
    arm64-v8a)
      echo "[sing-box] Compiling $abi..."
      (cd "$SRC_DIR" && CGO_ENABLED=0 GOOS=linux GOARCH=arm64 go build -trimpath -tags "$BUILD_TAGS" -ldflags "$LDFLAGS" -o "$OUT_DIR/$abi/libsingbox.so" ./cmd/sing-box)
      ;;
    armeabi-v7a)
      echo "[sing-box] Compiling $abi..."
      (cd "$SRC_DIR" && CGO_ENABLED=0 GOOS=linux GOARCH=arm GOARM=7 go build -trimpath -tags "$BUILD_TAGS" -ldflags "$LDFLAGS" -o "$OUT_DIR/$abi/libsingbox.so" ./cmd/sing-box)
      ;;
    x86_64)
      echo "[sing-box] Compiling $abi..."
      (cd "$SRC_DIR" && CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -tags "$BUILD_TAGS" -ldflags "$LDFLAGS" -o "$OUT_DIR/$abi/libsingbox.so" ./cmd/sing-box)
      ;;
  esac
  chmod 755 "$OUT_DIR/$abi/libsingbox.so"
done

ls -lh "$OUT_DIR"/*/libsingbox.so
