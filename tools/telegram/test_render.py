#!/usr/bin/env python3
"""Tests for tools/telegram/render.py.

Run with: python3 tools/telegram/test_render.py
"""
from __future__ import annotations

import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import render  # noqa: E402


class RenderTest(unittest.TestCase):
    def setUp(self) -> None:
        self.notes = (render.ROOT / "docs" / "play" / "release-notes-ru.md").read_text(
            encoding="utf-8"
        )
        self.template = (render.ROOT / "tools" / "telegram" / "message.ru.md").read_text(
            encoding="utf-8"
        )

    def test_every_release_section_fits_the_caption_limit(self) -> None:
        versions = re.findall(
            r"^#\s+Что нового\s+[—-]\s+([0-9]+\.[0-9]+\.[0-9]+)\s*$",
            self.notes,
            re.MULTILINE,
        )
        self.assertTrue(versions)
        for version in versions:
            with self.subTest(version=version):
                message = render.render(
                    version, "ruchej-dev/stopokhod", self.notes, self.template
                )
                self.assertLessEqual(len(message), render.MAX_CAPTION_LENGTH)
                self.assertIn(f"Стопоход {version}", message)
                self.assertIn(f"stopokhod-{version}-release.apk", message)
                self.assertNotRegex(message, r"@[A-Z]+@")

    def test_long_notes_are_trimmed_on_bullet_boundaries(self) -> None:
        long_notes = "# Что нового — 9.9.9\n\n" + "\n".join(
            f"- Пункт {index}: " + "очень длинное описание изменения " * 4
            for index in range(1, 30)
        )
        message = render.render(
            "9.9.9", "ruchej-dev/stopokhod", long_notes, self.template
        )
        self.assertLessEqual(len(message), render.MAX_CAPTION_LENGTH)
        self.assertIn("Пункт 1:", message)
        self.assertIn(render.TRUNCATION_NOTE, message)
        self.assertIn(
            "https://github.com/ruchej-dev/stopokhod/blob/main/CHANGELOG.md", message
        )

    def test_missing_section_is_an_error(self) -> None:
        with self.assertRaises(render.RenderError):
            render.render("8.8.8", "ruchej-dev/stopokhod", self.notes, self.template)

    def test_unreplaced_placeholder_is_an_error(self) -> None:
        template = self.template + "\n@UNKNOWN@\n"
        with self.assertRaises(render.RenderError):
            render.render("1.5.0", "ruchej-dev/stopokhod", self.notes, template)


if __name__ == "__main__":
    unittest.main(verbosity=2)
