#!/usr/bin/env python3
"""Renders the Russian Telegram release post.

    python3 tools/telegram/render.py <version> <owner/repo>

Fills tools/telegram/message.ru.md with the version, release/APK links and the "what's new"
section from docs/play/release-notes-ru.md. The result never exceeds the Telegram photo caption
limit (1024 characters): when the full list does not fit, the generator keeps complete bullets
and appends a link to the full changelog. Exits non-zero when the release notes for the requested
version are missing or the skeleton alone cannot fit the limit.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MAX_CAPTION_LENGTH = 1024
TRUNCATION_NOTE = "… Полный список изменений:"
PLACEHOLDER = re.compile(r"@[A-Z]+@")


class RenderError(Exception):
    """A release post cannot be rendered within the configured limits."""


def _whats_new_section(notes: str, version: str) -> str:
    match = re.search(
        rf"^#\s+Что нового\s+[—-]\s+{re.escape(version)}\s*$\n(.*?)(?=^#\s|\Z)",
        notes,
        re.MULTILINE | re.DOTALL,
    )
    if not match or not match.group(1).strip():
        raise RenderError(
            f"docs/play/release-notes-ru.md has no 'Что нового — {version}' section"
        )
    return match.group(1).strip()


def _fill(template: str, version: str, repository: str, whats_new: str) -> str:
    base = f"https://github.com/{repository}"
    replacements = {
        "@VERSION@": version,
        "@WHATSNEW@": whats_new,
        "@APK@": f"{base}/releases/download/v{version}/stopokhod-{version}-release.apk",
        "@URL@": f"{base}/releases/tag/v{version}",
        "@RELEASES@": f"{base}/releases",
        "@CHANGELOG@": f"{base}/blob/main/CHANGELOG.md",
    }
    message = template
    for placeholder, value in replacements.items():
        message = message.replace(placeholder, value)
    leftover = PLACEHOLDER.search(message)
    if leftover:
        raise RenderError(f"unreplaced placeholder {leftover.group(0)}")
    return message


def _bullet_blocks(whats_new: str) -> list[str]:
    """Groups the notes into list items so truncation never splits a bullet."""
    blocks: list[list[str]] = []
    for line in whats_new.splitlines():
        if line.startswith("- ") or not blocks:
            blocks.append([line])
        else:
            blocks[-1].append(line)
    return ["\n".join(block) for block in blocks]


def render(
    version: str,
    repository: str,
    notes_text: str,
    template_text: str,
    max_length: int = MAX_CAPTION_LENGTH,
) -> str:
    version = version.lstrip("v")
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise RenderError(f"invalid version {version!r}")
    if not re.fullmatch(r"[^/\s]+/[^/\s]+", repository):
        raise RenderError(f"invalid repository {repository!r}")

    whats_new = _whats_new_section(notes_text, version)
    message = _fill(template_text, version, repository, whats_new)
    if len(message) <= max_length:
        return message

    blocks = _bullet_blocks(whats_new)
    changelog = f"https://github.com/{repository}/blob/main/CHANGELOG.md"
    for count in range(len(blocks) - 1, 0, -1):
        shortened = "\n".join(blocks[:count]) + f"\n\n{TRUNCATION_NOTE} {changelog}"
        candidate = _fill(template_text, version, repository, shortened)
        if len(candidate) <= max_length:
            return candidate

    skeleton = _fill(
        template_text,
        version,
        repository,
        f"{TRUNCATION_NOTE} {changelog}",
    )
    raise RenderError(
        f"Telegram photo caption limit is {max_length} characters, "
        f"even the skeleton is {len(skeleton)}"
    )


def main(argv: list[str] | None = None) -> int:
    args = sys.argv[1:] if argv is None else argv
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    version, repository = args[0].lstrip("v"), args[1].strip()
    notes = (ROOT / "docs" / "play" / "release-notes-ru.md").read_text(encoding="utf-8")
    template = (ROOT / "tools" / "telegram" / "message.ru.md").read_text(encoding="utf-8")
    try:
        message = render(version, repository, notes, template)
    except RenderError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    print(message, end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
