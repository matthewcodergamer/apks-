# Footage Bench

Android workstation for preparing GTA reference footage for Claude Code — on the phone, no PC.

**Install (Samsung Galaxy A05, Android 8+, arm64):**
[Download FootageBench.apk](https://github.com/matthewcodergamer/apks-/releases/download/footage-bench-latest/FootageBench.apk)

## What it does

- **Preview before download**: paste a link to see the thumbnail, title, channel, duration and the estimated size — for the full video and for the selected section, in every download mode.
- **In-app playback**: tap the thumbnail for YouTube's real player inside the app, with a loading state, fullscreen, picture-in-picture and a retry panel instead of a black screen. It sends YouTube the required app Referer, which is what blocked playback before.
- **Mark from the player**: while watching, a live one-decimal time readout sits under the video. Tap **Mark start** and **Mark end** at the exact moments, then **Use section** — the timeline and both time fields fill in automatically.
- **Download** with yt-dlp as **video + audio**, **video only** or **audio only (MP3)**, either the whole video or one section. Best native quality (up to 4K), optional file name, metadata sidecar.
- **Draggable section picker**: drag either handle, drag the selected region or tap the track. Start, selected length and end update live, and marks taken in the player land here.
- **Digits-only time fields**: type `7` for `0:07`, `1234` for `12:34`, `12345` for `1:23:45`. No colons needed.
- **Trim / crop** with FFmpeg: lossless fast cuts or precise re-encodes, 9:16 / 1:1 / 16:9 or custom crop. Downloads can be named before saving; edits are auto-named from source, range and crop.
- **Clean audio** extraction: AAC 192k or WAV 48k, plus the original source is always kept.
- **Contact sheets**: nine-frame previews so Claude can “see” a clip without opening the video.
- **Claude handoff**: every edit gets a JSON manifest and the Library writes `CLAUDE_BRIEF.md`.
- **Organised library**: the ten GTA folders are created automatically.
- **iOS-style interface** with light and dark themes, one-handed quick actions and a job dock that shows exactly what is happening.

It keeps the source resolution, frame rate and audio quality. It never upscales, bypasses DRM or removes watermarks. Only download footage you own or have permission to use.

## Folder layout

```
Documents/GTAFootageWorkstation/
├── 01_Original_Sources
├── 02_4K_and_1080p_References
├── 03_Prison_Prologue
├── 04_Character_Actions
├── 05_Interactions
├── 06_Camera_Angles
├── 07_Clean_Audio
├── 08_Processed_Clips
├── 09_Contact_Sheets
└── 10_Claude_Reports_and_Manifests
```

Grant **All files access** in the Library tab so the folder is visible in Documents, to Claude Code (Termux) and over USB. Without it, the app falls back to its private storage and the Library tab shows a banner.

## Phone workflow

1. **Get** — paste a link (or press Enter) to preview it: thumbnail, title, duration and the estimated size. Choose video + audio, silent video or audio only, set the quality, then enable section-only mode and drag the timeline handles (or type digits). Name the file if you want a custom name, then download.
2. **Studio** — choose the clip, set the range, crop, choose audio, enable the contact sheet, add scene/character/action labels, process.
3. **Library** — open or share results, tap **Claude brief**, then point Claude Code at the library folder.

Tap the preview thumbnail to check the footage. Play, pause, seek and captions are YouTube's controls; the app adds fullscreen, a retry panel and picture-in-picture (or just swipe home on Android 12+), so it keeps playing while you set up the edit.

The engine checks for the latest yt-dlp **nightly** extractor when it starts (the recommended channel for regular yt-dlp users), so the “not the latest” warning and stale extractors are handled automatically. The installed version is shown in Settings and after the **yt-dlp** quick action. If the device is offline, the app continues with its current version.

Section downloads are staged in a private temporary folder and only moved into the library after a non-empty media file is verified. Incomplete `.part` files never appear as finished clips. Free storage is checked before the job, downloads run one fragment at a time, FFmpeg filter threads are limited, and cancelling cleans up the staging folder. This targets the overload/crash on lower-RAM phones.

Example manifest (`10_Claude_Reports_and_Manifests/*.json`):

```json
{
  "scene": "prison_prologue",
  "character": "lucia",
  "action": "walking_forward",
  "quality": "4K",
  "audio": "AAC 192k",
  "start_time": "00:12:34.200",
  "end_time": "00:12:41.800",
  "review_status": "needs_approval"
}
```

## Build

GitHub Actions builds, tests and signs the APK on every push that touches `footage-bench/` and publishes it to the `footage-bench-latest` release. See `.github/workflows/footage-bench.yml`.

Locally (with Android SDK 35 and JDK 17):

```bash
gradle :app:testDebugUnitTest :app:assembleRelease
```

Signing uses the personal sideload key at `signing/footagebench.jks` (alias/password `footagebench`). It is committed because this repo's CI token cannot manage Actions secrets; do not reuse it for a Play Store release.

## Notes

- APK is arm64-v8a only, to keep the download around 70–90 MB.
- First launch unpacks yt-dlp/Python and FFmpeg (roughly a minute). Later launches are instant.
- Downloads run while the app is open and the screen stays on. Keep Footage Bench in the foreground for long 4K downloads.
- yt-dlp updates itself nightly on launch; the **yt-dlp** quick action checks again and shows the installed version.
- Audio-only downloads are saved in `07_Clean_Audio`; video sources go to `01_Original_Sources`.
