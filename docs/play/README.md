# Play Store submission package

Everything needed to publish Stopokhod (`com.stopokhod.app`) to Google Play. Technical documents
are in English; the store listing and release notes are provided in both store languages.

| Document | Purpose |
|---|---|
| [`data-safety.md`](data-safety.md) | Answers for the Play Data Safety form |
| [`permissions.md`](permissions.md) | Permission declarations and `ACTIVITY_RECOGNITION` rationale |
| [`content-rating.md`](content-rating.md) | Content rating questionnaire answers and target audience |
| [`store-listing-en.md`](store-listing-en.md) | English listing: title, short/full description |
| [`store-listing-ru.md`](store-listing-ru.md) | Russian listing: title, short/full description |
| [`release-notes-ru.md`](release-notes-ru.md) | Russian "What's new" text for the release |
| [`release-checklist.md`](release-checklist.md) | Release checklist and rollout procedure |
| [`../RELEASING.md`](../RELEASING.md) | Versioning, local release script, GitHub Actions release workflow and update check |

## Assets

- **Privacy policy**: [`../PRIVACY.md`](../PRIVACY.md) — publish at a public URL before submitting.
- **Screenshots**: ready-to-upload 822×1782 PNGs are in
  [`screenshots/en/`](screenshots/en/) and [`screenshots/ru/`](screenshots/ru/): Today, Report,
  Profile, Settings/Data, Info/About, Workout and Delete data & trash. They are copies of the
  latest Roborazzi goldens from `feature/{today,report,profile,settings,info,workout}/src/test/screenshots/`;
  re-copy them after `./gradlew recordRoborazziDebug` whenever the UI changes.
- **RuStore screenshots**: ten 9:16 JPGs (1080×1920) in [`rustore/ru/`](rustore/ru/) show Today
  with the goal streak and step editing, Report, Workout plan, active route segments, saved
  session, the recorded route map on real tracks, workout history, widgets, Settings and
  data/privacy.
  They are built from the `rustore_*` Roborazzi store tests with
  `python3 tools/make_rustore_screenshots.py`; re-record those tests and rerun the script after
  UI changes.
- **App icon**: `docs/icons/01-warm_512.png` (512×512 PNG).
- **Feature graphic**: [`feature-graphic.png`](feature-graphic.png) (1024×500), generated from
  `docs/social-preview.png`.
- **VK Stories**: vertical 15-second clip [`vk/stopokhod-story-music.mp4`](vk/stopokhod-story-music.mp4)
  with a cover still and silent variant, generated from the RuStore screenshots by
  `tools/make_vk_story.py` and `tools/make_vk_story_music.py`.
