# Video Diary

A video diary for Android: record a short video, find it later by tag, date or what was said. A commercial service
is planned (D-012); the current stage is an MVP (D-020).

## Features

Recording
- Record opens the camera and waits, so that both cameras and the small window can be set up first; a setting makes
  the recording start by itself. The home screen widget and the app shortcut always record at once.
- Pause and switching between the front and back camera while recording; a blinking REC indicator.
- Picture in picture on phones that can run both cameras at once, switched on and off with "2 CAM" also
  during a recording: the back camera fills the picture and the front one is in a small window that can be
  dragged. All of it is one video file.
- A recording is saved as soon as it stops, including when it is interrupted.
- Screen and video orientation follow the way the phone is held.
- The place of each recording is saved if permitted, rounded to about 1 km unless "Exact location" is on.

Finding
- Three views: Tags (a ball of all tags), Calendar (months with videos by week), By tag (one folder per tag).
- Several selected tags show the videos that have at least one of them.
- A date picker selects one day or a range of days; dates and tags work together.
- Each note gets a default tag with the creation date and time, e.g. `20.12.2026 14:30`; own tags can be added and removed.

Video screen
- Playback with a full screen button, and deletion.
- Mood chosen by the user; with transcripts on, the app also suggests one.

Look
- Two looks: Classic (colour themes Violet, Ocean, Sunset or the wallpaper colours on Android 12+, and a choice of
  background colours) and Cockpit.

Account (optional)
- Google sign-in, upload (Wi-Fi only by default), synchronisation between phones.
- Transcripts, automatic tags, suggested mood and search in transcripts, after the user turns transcripts on.
- Questions to the diary, answered with the recordings the answer comes from.
- Selectable ways to make tags (server, audio first, speech to text on the phone, the user's ChatGPT plan) with the
  time of each, for comparison.
- A technical log of the synchronisation is sent to the server while signed in.

Without an account everything is stored only on the phone.

## Architecture

- `app/`: notes are stored on the phone first (`NoteRepository`, Room). The `sync` package copies them to the server:
  notes are identified by `uuid`, tags changed on both sides are merged, deletions are propagated.
- `backend/`: API and worker, see `backend/README.md`.
- `infra/`: Terraform for Google Cloud, see `infra/README.md`.
- `docs/decision-log.md`: decisions and their reasons.

The app builds without a server configuration and then works on the phone only.

## Stack

Kotlin, Jetpack Compose (Material 3), CameraX, Room, Media3 (ExoPlayer), Coil.

## Build

GitHub Actions (`.github/workflows/build-apk.yml`) builds and tests the APK.

- A pull request into `main` publishes a **pre-release** for testing on a phone before the merge.
- A push to `main` publishes a release. The latest one is always available at:

`https://github.com/andrii-tarantsov/video-diary/releases/latest/download/video-diary.apk`

Local build (requires Android Studio, or Gradle 8.9 and JDK 17):

```bash
gradle :app:assembleDebug
```

## Install on a phone

1. Open the APK link in the phone's browser.
2. Allow installs from the browser if Android asks.
3. Install the app and grant camera and microphone access (location is optional).

## Signing

Run `bash scripts/setup-signing.sh` once. It creates a permanent key, stores it in GitHub Secrets
and starts a new build. Until then builds are signed with the CI runner's debug key, and an update
may fail to install over an older build. Uninstalling the app deletes every recording that has not been uploaded.
