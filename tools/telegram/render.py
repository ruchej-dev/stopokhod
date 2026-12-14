#!/usr/bin/env python3
"""Renders the Russian Telegram release post.

    python3 tools/telegram/render.py <version> <owner/repo>

Fills tools/telegram/message.ru.md with the version, release/APK links and the "what's new"
section from docs/play/release-notes-ru.md. Exits non-zero when the release notes for the
requested version are missing so a release cannot be announced without its changes.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        return 2
    version = sys.argv[1].lstrip("v")
    repository = sys.argv[2].strip()
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        print(f"error: invalid version {version!r}", file=sys.stderr)
        return 2
    if not re.fullmatch(r"[^/\s]+/[^/\s]+", repository):
        print(f"error: invalid repository {repository!r}", file=sys.stderr)
        return 2

    notes = (ROOT / "docs" / "play" / "release-notes-ru.md").read_text(encoding="utf-8")
    match = re.search(
        rf"^#\s+Что нового\s+[—-]\s+{re.escape(version)}\s*$\n(.*?)(?=^#\s|\Z)",
        notes,
        re.MULTILINE | re.DOTALL,
    )
    if not match or not match.group(1).strip():
        print(
            f"error: docs/play/release-notes-ru.md has no 'Что нового — {version}' section",
            file=sys.stderr,
        )
        return 1
    whats_new = match.group(1).strip()

    base = f"https://github.com/{repository}"
    message = (ROOT / "tools" / "telegram" / "message.ru.md").read_text(encoding="utf-8")
    replacements = {
        "@VERSION@": version,
        "@WHATSNEW@": whats_new,
        "@APK@": f"{base}/releases/download/v{version}/stopokhod-{version}-release.apk",
        "@URL@": f"{base}/releases/tag/v{version}",
        "@RELEASES@": f"{base}/releases",
        "@CHANGELOG@": f"{base}/blob/main/CHANGELOG.md",
    }
    for placeholder, value in replacements.items():
        message = message.replace(placeholder, value)
    leftover = re.search(r"@[A-Z]+@", message)
    if leftover:
        print(f"error: unreplaced placeholder {leftover.group(0)}", file=sys.stderr)
        return 1
    print(message, end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
