# CleanSpace

On-device, privacy-first Android storage cleaner designed for fast, confident human decisions. Zero internet permission; all analysis runs locally; everything goes to 30-day trash first.

## Architecture (3 Modules)

- **`:core`** — Pure Kotlin JVM module (no Android imports, no `java.io.File`, no `java.time`). Holds all domain models, sensitivity thresholds (`Strict / Balanced / Broad`), detection & grouping rules, the 5 platform interfaces (`MediaLibrary`, `Analyzer`, `Trash`, `Compressor`, `AppStats`), and the 4 enforced safety rules (`SafetyEngine`). Shared JSON test cases live in `core/src/test/resources/cases/shared_cases.json` for future iOS parity.
- **`:platform-android`** — Android implementations of `:core`'s 5 interfaces, Room database (`media_item`, `item_group`, `group_member`, `decision`, `batch`, `trash_entry`, `progress`, `month_status`), DataStore settings, crash logger, decision JSON export/import, Media3 HEVC video shrinker with resolution caps, frame-rate-aware bitrate and HDR handling, and WorkManager background jobs.
- **`:app`** — Jetpack Compose + Material 3 UI with two product flavors from day one:
  - **`full`** (personal sideload): All files access (`MANAGE_EXTERNAL_STORAGE`), skip-confirmation media trash (`MANAGE_MEDIA`), Usage Access (`PACKAGE_USAGE_STATS` for Biggest apps), Files card, and hidden messenger folders.
  - **`play`** (Play Store): Standard media permissions only; hides `Files` and `Biggest apps`.

## Video review

Use the shrink control on a video in a set to make a smaller copy while reviewing what to keep or remove. The default caps the short edge at 1080p and never upscales. The 1440p option retains more detail on high-resolution footage, and 720p and 480p trade detail for size. The hardware encoder targets variable bitrate based on output pixel count and source frame rate. HDR is retained when the device supports it and may be tone-mapped to SDR on other devices.

Open **Compressions** to compare the original and the smaller copy at the same playback position. Both views support full-screen playback. Once you are happy with the smaller copy, you can send the original to 30-day trash from the comparison.

## Cloud Builds (GitHub Actions)

Every push to `main` runs `.github/workflows/build.yml`:
1. Executes `:core:test` (all detection rules, 4 safety rules, and shared JSON cases).
2. Builds `fullRelease` and `playRelease` APKs.
3. Uploads unzipped APKs directly as GitHub Actions artifacts (`archive: false`).

### Signing with a Fixed Keystore
To keep app data and permissions across updates, add these repository secrets in GitHub:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

If those secrets are not set yet, release builds automatically fall back to debug signing so CI stays green immediately.

## Documentation

- [docs/rules.md](docs/rules.md) — Complete plain-language specification of all rules, thresholds, and safety invariants (including iOS handoff reference).
