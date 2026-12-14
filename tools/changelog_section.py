#!/usr/bin/env python3
"""Prints the CHANGELOG.md section for a version, e.g. `1.2.0`.

Used by the local release script and by the GitHub release workflow to fill the release notes.
Exit code 1 when the version has no section.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    version = sys.argv[1].lstrip("v")
    changelog = Path("CHANGELOG.md")
    if not changelog.is_file():
        print("error: CHANGELOG.md not found", file=sys.stderr)
        return 1
    text = changelog.read_text(encoding="utf-8")
    pattern = re.compile(
        rf"^## \[{re.escape(version)}\].*?$\n(.*?)(?=^## \[|\Z)",
        re.MULTILINE | re.DOTALL,
    )
    match = pattern.search(text)
    if not match:
        print(f"error: CHANGELOG.md has no section for {version}", file=sys.stderr)
        return 1
    print(match.group(1).strip())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
