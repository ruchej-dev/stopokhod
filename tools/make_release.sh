#!/usr/bin/env bash
# Local release pipeline: bump version.properties, run the quality gates, build the signed
# APK/AAB and stage the artifacts in dist/ together with the mapping file and release notes.
#
# Usage: tools/make_release.sh <versionName>    (for example: 1.2.0)
# The matching `## [<versionName>] - YYYY-MM-DD` section must already exist in CHANGELOG.md.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_DIR"

VERSION="${1:-}"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "Использование: tools/make_release.sh <версия, например 1.2.0>" >&2
    exit 2
fi

if ! grep -q "^## \[$VERSION\]" CHANGELOG.md; then
    echo "Добавьте в CHANGELOG.md раздел '## [$VERSION] - YYYY-MM-DD' перед сборкой релиза." >&2
    exit 1
fi

if [[ ! -f keystore.properties ]]; then
    echo "Нет keystore.properties — release-сборка должна быть подписана (см. docs/RELEASING.md)." >&2
    exit 1
fi

# Fail before the long build if the Telegram caption or release notes are invalid.
python3 tools/telegram/test_render.py
python3 tools/telegram/render.py "$VERSION" "ruchej-dev/stopokhod" >/dev/null

ORIGINAL_VERSION="$(cat version.properties)"
restore_on_error() {
    local status="$?"
    if [[ "$status" -ne 0 ]]; then
        printf '%s\n' "$ORIGINAL_VERSION" > version.properties
        echo "Релиз не собран; version.properties восстановлен." >&2
    fi
    exit "$status"
}
trap restore_on_error EXIT

CURRENT_CODE="$(sed -n 's/^versionCode=//p' version.properties)"
NEXT_CODE=$((CURRENT_CODE + 1))
{
    echo "# Incremented by hand (or by CI) for every release. Never reuse a versionCode."
    echo "versionCode=$NEXT_CODE"
    echo "versionName=$VERSION"
} > version.properties

echo "Собираю релиз $VERSION (versionCode $NEXT_CODE)..."

./gradlew \
    testDebugUnitTest :core:model:test \
    lintDebug detekt spotlessCheck \
    verifyRoborazziDebug \
    :core:model:koverVerify \
    :core:data:koverVerifyDebug \
    :core:sensor:koverVerifyDebug \
    :core:tracking:koverVerifyDebug \
    :app:assembleRelease \
    :app:bundleRelease \
    --stacktrace

mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk "dist/stopokhod-$VERSION-release.apk"
cp app/build/outputs/bundle/release/app-release.aab "dist/stopokhod-$VERSION-release.aab"
MAPPING="app/build/outputs/mapping/release/mapping.txt"
if [[ -f "$MAPPING" ]]; then
    cp "$MAPPING" "dist/stopokhod-$VERSION-mapping.txt"
fi
python3 tools/changelog_section.py "$VERSION" > "dist/stopokhod-$VERSION-release-notes.md"

echo
echo "Релиз $VERSION собран."
echo "Артефакты:"
ls -lh dist/stopokhod-"$VERSION"-*
echo
echo "Дальше:"
echo "  1. Проверьте diff и закоммитьте version.properties и CHANGELOG.md."
echo "  2. Поставьте тег и отправьте его: git tag v$VERSION && git push origin v$VERSION"
echo "  3. GitHub Actions workflow 'Release' соберёт подписанные артефакты и опубликует GitHub Release."
