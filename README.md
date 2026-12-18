# CleanSpace

On-device, privacy-first Android storage cleaner designed for fast, confident human decisions. Zero internet permission; all analysis runs locally; everything goes to 30-day trash first.

## Architecture (3 Modules)

- **`:core`** — Pure Kotlin JVM module (no Android imports, no `java.io.File`, no `java.time`). Holds all domain models, sensitivity thresholds (`Strict / Balanced / Broad`), detection & grouping rules, the 5 platform interfaces (`MediaLibrary`, `Analyzer`, `Trash`, `Compressor`, `AppStats`), and the 4 enforced safety rules (`SafetyEngine`). Shared JSON test cases live in `core/src/test/resources/cases/shared_cases.json` for future iOS parity.
- **`:platform-android`** — Android implementations of `:core`'s 5 interfaces, Room database (`media_item`, `item_group`, `group_member`, `decision`, `batch`, `trash_entry`, `progress`, `month_status`), DataStore settings, crash logger, decision JSON export/import, Media3 HEVC video shrinker with resolution caps, frame-rate-aware bitrate and HDR handling, and WorkManager background jobs.
- **`:app`** — Jetpack Compose + Material 3 UI with two product flavors from day one:
  - **`full`** (personal sideload): All files access (`MANAGE_EXTERNAL_STORAGE`), skip-confirmation media trash (`MANAGE_MEDIA`), Usage Access (`PACKAGE_USAGE_STATS` for Biggest apps), Files card, and hidden messenger folders.
  - **`play`** (Play Store): Standard media permissions only; hides `Files` and `Biggest apps`.

## Video review

Use the shrink control on a video in a set. The default caps the short edge at 1080p without upscaling. High-resolution footage also offers 1440p and **Original resolution**. The settings dialog reads the actual frame rate when the video reports one. HEVC variable bitrate adjusts to output pixel count and source frame rate. HDR is retained on supported devices and may be tone-mapped to SDR on other devices. New exports write the available recording date and GPS location into the MP4, along with supported descriptive tags such as title, author, and artist. The export recalculates properties such as resolution and bitrate. Camera-specific metadata and extra tracks can vary by format.

Completed copies are saved to **Movies/CleanSpace**. Use **Review result** on the completion message or tap the completion notification to compare the original and the smaller copy at the same playback position. Both views support full screen. To keep the compressed video, choose **Keep smaller copy** and confirm. CleanSpace verifies the smaller copy in the original folder before sending the old video to 30-day trash. If Android requests system confirmation, cancelling it leaves the original in place. You can also send the smaller copy to trash from the comparison.

## On-device checks

On the same Android phone and media library, compare the previous APK and the new APK separately. Record median time to the first video results, time until a first scan finishes, time for an unchanged repeat scan, and frame timing while scrolling during analysis. With a debuggable build, Perfetto can capture the app's `CleanSpace scan`, `CleanSpace analyze library`, and `CleanSpace shrink video` trace sections.

For export, use the same 1080p portrait clip, a 4K/60 HDR clip with motion, and an already-small clip. Compare export time, file size, and full-screen detail, motion, and colors at the same timestamps. Check first-scan results with and without all-files access, cancel an export, and check low storage and restricted source folders. Confirm the original can still be played after a failed export or after sending the smaller copy to trash. Check that the exported file reports the same recording date and GPS location in a metadata viewer. Test the comparison and regular preview controls in portrait and landscape with both Android navigation modes.

## Cloud Builds (GitHub Actions)

Every push to `main` runs `.github/workflows/build.yml`:
1. Executes `:core:test` for detection and safety rules and `:platform-android:testDebugUnitTest` for video metadata parsing.
2. Builds `fullRelease` and `playRelease` APKs.
3. Uploads unzipped APKs directly as GitHub Actions artifacts (`archive: false`).

### Signing with a Fixed Keystore
Updates only install over an earlier build if both use the same key. To create a permanent key and add it to GitHub on Windows, run `powershell -ExecutionPolicy Bypass -File scripts/create-signing-key.ps1` once, then back up the key file and its password.

To keep app data and permissions across updates with an existing key, add these repository secrets in GitHub instead:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` or `.p12` keystore
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

If those secrets are not set yet, release builds fall back to a temporary debug key and the build shows a warning. Those APKs usually require uninstalling the previous version, which deletes the app's data.

## Documentation

- [docs/rules.md](docs/rules.md) — Complete plain-language specification of all rules, thresholds, and safety invariants (including iOS handoff reference).
