#!/usr/bin/env python3
"""Builds 9:16 RuStore screenshots from the Roborazzi store-screenshot goldens.

Run after recording the RuStore store tests:

    ./gradlew :feature:today:testDebugUnitTest --tests "*ScreenshotTest*" \
        :feature:report:testDebugUnitTest --tests "*ScreenshotTest*" \
        :feature:settings:testDebugUnitTest --tests "*ScreenshotTest*" \
        :feature:workout:testDebugUnitTest --tests "*ScreenshotTest*" \
        -Proborazzi.test.record=true
    python3 tools/make_rustore_screenshots.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUTPUT_DIR = ROOT / "docs" / "play" / "rustore" / "ru"
TARGET_SIZE = (1080, 1920)

SCREENSHOTS = [
    ("01_today.jpg", "feature/today/src/test/screenshots/rustore_today_ru.png"),
    ("02_report.jpg", "feature/report/src/test/screenshots/rustore_report_ru.png"),
    ("03_workout_plan.jpg", "feature/workout/src/test/screenshots/rustore_workout_plan_ru.png"),
    ("04_workout_active.jpg", "feature/workout/src/test/screenshots/rustore_workout_active_ru.png"),
    ("05_workout_detail.jpg", "feature/workout/src/test/screenshots/rustore_workout_detail_ru.png"),
    ("06_route_map.jpg", "feature/workout/src/test/screenshots/rustore_route_map_ru.png"),
    ("07_workout_history.jpg", "feature/workout/src/test/screenshots/rustore_workout_history_ru.png"),
    ("08_widgets.jpg", "feature/today/src/test/screenshots/rustore_widgets_ru.png"),
    ("09_settings.jpg", "feature/settings/src/test/screenshots/rustore_settings_ru.png"),
    ("10_data_privacy.jpg", "feature/settings/src/test/screenshots/rustore_data_ru.png"),
]


def main() -> None:
    missing = [source for _, source in SCREENSHOTS if not (ROOT / source).exists()]
    if missing:
        raise SystemExit(
            "Missing Roborazzi goldens (record the store tests first):\n  " + "\n  ".join(missing)
        )
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    for old in list(OUTPUT_DIR.glob("*.jpg")) + list(OUTPUT_DIR.glob("*.png")):
        old.unlink()
    for name, source in SCREENSHOTS:
        image = Image.open(ROOT / source).convert("RGB")
        if image.size != TARGET_SIZE:
            image = image.resize(TARGET_SIZE, Image.LANCZOS)
        destination = OUTPUT_DIR / name
        image.save(destination, "JPEG", quality=92, optimize=True, progressive=True)
        print(f"{destination.relative_to(ROOT)} <- {source} ({destination.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
