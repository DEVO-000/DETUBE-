#!/usr/bin/env bash
# DETUBE+ Native: build, sign and publish a release to GitHub (free update channel).
#
#   scripts/release.sh 2.5.4 "Что нового в этой версии"
#
# Required environment:
#   DETUBE_KEYSTORE_PATH, DETUBE_STORE_PASSWORD, DETUBE_KEY_ALIAS, DETUBE_KEY_PASSWORD  — signing key
#   GITHUB_TOKEN                                                                      — token with push access to the repo
# Optional:
#   GRADLE_BIN (default ./gradlew), SKIP_BUILD=1 (publish an already built APK from dist/)
set -euo pipefail

VERSION="${1:?usage: release.sh X.Y.Z \"notes\"}"
NOTES="${2:-}"
REPO="DEVO-000/DETUBE-"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

: "${GITHUB_TOKEN:?GITHUB_TOKEN is required}"
if [[ "${SKIP_BUILD:-0}" != "1" ]]; then
  : "${DETUBE_KEYSTORE_PATH:?DETUBE_KEYSTORE_PATH is required}"
  : "${DETUBE_STORE_PASSWORD:?DETUBE_STORE_PASSWORD is required}"
  : "${DETUBE_KEY_ALIAS:=detube}"
  : "${DETUBE_KEY_PASSWORD:?DETUBE_KEY_PASSWORD is required}"
  [[ -f "$DETUBE_KEYSTORE_PATH" ]] || { echo "keystore not found: $DETUBE_KEYSTORE_PATH" >&2; exit 1; }
fi

# 1. bump version in app/build.gradle.kts
GRADLE_FILE="app/build.gradle.kts"
CUR_CODE="$(grep -oE 'versionCode = [0-9]+' "$GRADLE_FILE" | head -1 | grep -oE '[0-9]+')"
CUR_NAME="$(grep -oE 'versionName = "[^"]+"' "$GRADLE_FILE" | head -1 | grep -oE '"[^"]+"' | tr -d '"')"
NEW_CODE=$((CUR_CODE + 1))
echo "version: $CUR_NAME ($CUR_CODE) -> $VERSION ($NEW_CODE)"
sed -i -E "s/versionCode = [0-9]+/versionCode = $NEW_CODE/; s/versionName = \"[^\"]+\"/versionName = \"$VERSION\"/" "$GRADLE_FILE"

if [[ "${SKIP_BUILD:-0}" != "1" ]]; then
  # 2. build + sign
  export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  GRADLE_BIN="${GRADLE_BIN:-./gradlew}"
  "$GRADLE_BIN" -q :app:assembleMobileRelease
  mkdir -p dist
  cp app/build/outputs/apk/mobile/release/app-mobile-release.apk "dist/DETUBE-v$VERSION.apk"
fi
APK="dist/DETUBE-v$VERSION.apk"
[[ -f "$APK" ]] || { echo "APK not found: $APK" >&2; exit 1; }
APK_SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
echo "APK: $APK ($(stat -c%s "$APK") bytes) sha256=$APK_SHA"

# 3. commit + tag + push
git add "$GRADLE_FILE"
git commit -q -m "v$VERSION: bump version to $VERSION ($NEW_CODE)" || true
git tag -f "v$VERSION" >/dev/null
AUTH="Authorization: Bearer $GITHUB_TOKEN"
git -c http.extraheader="$AUTH" push -q origin HEAD:"${GITHUB_REF_NAME:-main}"
git -c http.extraheader="$AUTH" push -q origin "v$VERSION"

# 4. release with the APK asset
BODY="${NOTES}

SHA-256: \`$APK_SHA\`
Пакет: \`app.tubebox\`, versionCode $NEW_CODE.
Обновление придёт в установленное приложение автоматически (проверка при запуске, при возврате и каждые 30 минут)."
RELEASE_JSON="$(python3 - "$VERSION" "$BODY" <<'PY'
import json, sys
print(json.dumps({"tag_name": "v" + sys.argv[1], "name": "DETUBE+ " + sys.argv[1], "body": sys.argv[2], "draft": False, "prerelease": False, "make_latest": "true"}))
PY
)"
RELEASE_ID="$(curl -s -m 60 -X POST -H "$AUTH" -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/$REPO/releases" -d "$RELEASE_JSON" | python3 -c 'import json,sys; d=json.load(sys.stdin); print(d.get("id") or ("ERROR: " + str(d.get("message")))))')"
[[ "$RELEASE_ID" =~ ^[0-9]+$ ]] || { echo "release failed: $RELEASE_ID" >&2; exit 1; }
UPLOAD_URL="$(curl -s -m 60 -H "$AUTH" "https://api.github.com/repos/$REPO/releases/$RELEASE_ID" | python3 -c 'import json,sys; print(json.load(sys.stdin)["upload_url"].split("{")[0])')"
curl -s -m 900 -X POST -H "$AUTH" -H "Content-Type: application/vnd.android.package-archive" \
  "${UPLOAD_URL}?name=DETUBE-v$VERSION.apk" --data-binary "@$APK" | python3 -c 'import json,sys; d=json.load(sys.stdin); print("asset:", d.get("name"), d.get("size"), d.get("state"), d.get("message",""))'
echo "Done: https://github.com/$REPO/releases/tag/v$VERSION"
