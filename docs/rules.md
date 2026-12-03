# CleanSpace Rules & Thresholds Reference

This document explains every detection rule, threshold, and safety invariant in plain language so Android and iOS share identical behavior. All rules live once in `:core` and are verified against `core/src/test/resources/cases/shared_cases.json`.

## 1. Core Principles

1. **The app finds, you decide.** Only two things start pre-selected:
   - Exact duplicates (extras only; keeps Camera copy, otherwise oldest).
   - Near-identical similar sets (extras only; keeps ★ sharpest shot).
2. **Cast a wide net.** Default sensitivity is **Broad**.
3. **Biggest first.** Lists and sets are sorted by size descending (except Screenshots, which are oldest first).
4. **Reversible by default.** Removals always go to 30-day trash first.
5. **Private.** Zero internet permission; all analysis runs on-device.

## 2. Four Enforced Safety Rules (`SafetyEngine`)

1. **Trash first:** Review actions only move items to trash (MediaStore trash for indexed media; `Documents/.CleanSpaceTrash` with `.nomedia` + `manifest.json` for non-media files). Permanent deletion exists only on the Trash screen behind a second confirmation dialog.
2. **Never delete the last copy:** Every duplicate group and set must keep at least 1 item. Set View's Confirm button is disabled otherwise, and `SafetyEngine` rescues the keeper if a caller attempts to remove all members.
3. **Re-check right before acting:** Every item to trash must still exist, be readable, and have the exact same size and modified timestamp as during review. If it belongs to a group, at least one kept mate must still exist and be readable. Failing items are skipped and reported.
4. **Favorites & Protected are never suggested:** System favorites, `PROTECTED` items, and already-trashed items are excluded from all suggestions. Failed analyses fail closed (never pre-selected).

## 3. Scan Rules

- **Dates:** EXIF Date Taken → Date in filename (`IMG-20230512-WA0003`, `Screenshot_20240301-...`) → File modified date.
- **Moments:** New moment starts after a ≥ 2-hour gap between items.
- **Recent items:** Items from the last 3 days are excluded from suggestions, **except Exact Duplicates**.
- **Hidden folders:** `.nomedia` folders are skipped except known messenger folders (`/whatsapp/`, `/telegram/`, `/viber/`, `/signal/`, `/messenger/`), unless the user enables hidden folders in Settings.
- **`Only photo from this moment`:** Shown on a camera photo in *Probably not keepers* when no other camera photo was taken within ±30 minutes.

## 4. Sensitivity Thresholds (`ThresholdsConfig`)

| Rule | Strict | Balanced | Broad (default) |
| --- | --- | --- | --- |
| Near-identical similar set | ≤ 60 s, dHash ≤ 4 | ≤ 60 s, dHash ≤ 6 | ≤ 60 s, dHash ≤ 8 |
| Broad similar set | ≤ 10 min, dHash ≤ 8 | ≤ 10 min, dHash ≤ 11 | ≤ 10 min, dHash ≤ 14 |
| Large video threshold | ≥ 100 MB | ≥ 75 MB | ≥ 50 MB |
| Video takes | ≤ 10 min, first-frame dHash ≤ 14 | ≤ 10 min, dHash ≤ 14 | ≤ 10 min, dHash ≤ 14 |
| Very blurry (library percentile, ≥ 200 camera photos baseline) | Bottom 4% | Bottom 7% | Bottom 10% |
| Very blurry (relative to sharpest in set) | < 28% | < 35% | < 40% |
| Somewhat blurry (weak) | Bottom 10% | Bottom 18% | Bottom 25% |
| Pocket shot (strong) | Brightness < 30 & edge < 1.5% | Brightness < 30 & edge < 1.5% | Brightness < 30 & edge < 1.5% |
| Too dark (weak) | Brightness < 35 | Brightness < 42 | Brightness < 50 |
| Blown out (weak) | > 70% pixels > 245 | > 60% pixels > 245 | > 50% pixels > 245 |
| Almost empty (weak) | Edge density < 1.0% | Edge density < 1.5% | Edge density < 2.0% |
| Tiny image (strong, non-screenshot) | < 0.5 MP | < 0.5 MP | < 0.5 MP |
| Very short video (strong) | < 2 s | < 2 s | < 2 s |
| Mostly dark/blurry video (strong) | ≥ 4 of 6 frames | ≥ 4 of 6 frames | ≥ 4 of 6 frames |
| Nothing changes video (weak) | > 30 s, frame diff ≤ 2.0 | > 30 s, frame diff ≤ 2.0 | > 30 s, frame diff ≤ 2.0 |

*Note on Portrait / Bokeh photos:* Android computes sharpness as the **maximum Laplacian variance across a 3×3 spatial grid** on a 512 px downscaled bitmap, so sharp subjects against blurred backgrounds are not falsely flagged as blurry.
