# On-Device AI Storage Cleaner (Personal S23 Edition) — Phases 1–3

100% on-phone, $0 cloud-cost Android storage cleaner for a sideloaded personal install on a **Galaxy S23**.

## What Is Built (Phases 1, 2 & 3)

### Phase 1: Foundation, Instant Quick Wins & Built-In Restore
- **Room DB (`CleanerDatabase`)**: Per-file `reviewedState` (`UNSEEN`, `KEEP`, `PROTECTED`, `STAGED`, `TRASHED`) by canonical file key, cached `sha256` & `dHash`, video dimensions/duration, Layer 2 restore metadata (`TrashedHoldingEntity`), permanent cross-album exemptions (`CrossAlbumExemptionEntity`), and custom protected paths (`ProtectedPathEntity`).
- **Permissions**: `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`. **`MANAGE_MEDIA` is intentionally omitted** so Android's native system confirmation popup acts as an extra OS-level lock on top of the app's 3-Gate flow.
- **3-Gate Confirmation Flow**:
  1. **Gate 1 — Staging Only**: Persistent bottom Staging Cart (`X items • Y MB [Review & Apply]`). Zero files change while browsing.
  2. **Gate 2 — Final Manifest**: Expandable categorized sheet where every individual file can be unchecked, displaying Layer 1 (`MediaStore Trash`) vs. Layer 2 (`/.CleanerTrash/`).
  3. **Gate 3 — Explicit "Are You Sure?" Dialog**: Exact item count, size, and explicit verbs (**Move to Trash** / **Cancel**).
- **2-Layer Reversible Trash & Built-In Restore Screen**:
  - **Layer 1**: `MediaStore.createTrashRequest()` + direct `MATCH_ONLY` trashed query so items appear even when Samsung Gallery hides them.
  - **Layer 2**: `/.CleanerTrash/` holding folder (with `.nomedia`) preserving original paths for 1-tap restore.
  - Permanent erasure **only** exists on the Trash tab behind a second explicit warning dialog.
- **Fast-Start Scanner & Detectors**:
  - Instant metadata-only first-launch scan.
  - **Size-First SHA-256** exact duplicate detector (never hashes unique-sized files; isolates intentional **Cross-Album Copies** as unchecked-by-default with a permanent **Keep in Both** button).
  - **WhatsApp `Sent` Sweeper** using 64-bit `dHash`, pre-selecting **only** when the matching original is confirmed present on disk in `DCIM/Camera`.

### Phase 2: Foreground Video Shrinker (AndroidX Media3)
- **Foreground Service (`VideoShrinkForegroundService`)** with live progress notification running **Media3 `Transformer`** hardware 4K → 1080p HEVC encoding.
- **Three Mandatory Pre-Flight Checks**:
  1. **Metadata Preservation**: Copies original capture date & GPS metadata onto the shrunk file + MediaStore row so it stays in its original Gallery date & quest.
  2. **S23 HDR10+ Verification**: Detects PQ/HLG HDR clips via `MediaMetadataRetriever` and offers safe OpenGL HDR→SDR tone-mapping (or raw HDR preservation).
  3. **Google Photos Cloud Storage Warning**: Prominent notice before shrinking explaining that Google Photos treats the re-encoded file as a new item.
- **Non-Destructive Flow + 5-Second Quality Preview**: Saves `<name>_1080p_hevc.mp4` alongside the original, lets you toggle Original vs. Shrunk in a 5-second Media3 `ExoPlayer` preview, and only moves the original to Trash after you stage it through the 3-Gate flow.

### Phase 3: Space-Sorted Quests, Bursts & Multi-Take Videos
- **Space-Sorted Quests (`QuestGrouper`)**: Groups media by Month (merging small months into Quarters) and sorts by **reclaimable MB descending**, not date.
- **Strict 4-Step Trust-Building Order inside each Quest**:
  1. **Instant Junk**: Pitch-black pocket shots, blank frames, extreme motion blur.
  2. **Similar Photo Bursts**: 5-minute window + `dHash` similarity + relative sharpness + **Google ML Kit Face Detection** open-eyes check; pins the 1 Best Shot and launches **Synced Zoom Compare** (pinch-zoom/pan syncs across every photo in the filmstrip).
  3. **Multi-Take Videos**: 2+ large videos within 10 minutes (never auto-picks a winner) with 4-frame **Keyframe Strip** via Media3 `FrameExtractor`.
  4. **Temporary Utility**: On-device **Google ML Kit OCR** + age scoring for expired boarding passes, old OTPs/tracking screenshots, and **Receipts (> 30 days)** with an **Archive / Keep for Taxes** action alongside Trash.

## Building & Sideloading on Your S23
1. Open this folder in **Android Studio** (JDK 17 + Android SDK 35).
2. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Connect your Galaxy S23 over USB or Wireless Debugging and run **Run 'app'** (or `./gradlew assembleDebug`).
4. **Stop & Measure** total GB reclaimed across Phases 1–3 before deciding whether to add Phase 4 (LiteRT + MobileCLIP INT8 & Shizuku sweeper).
