# Video Diary

A simple Android proof of concept: record a short video and save it to a diary with tags.

## Features

- Record video inside the app: one tap on Record opens the front camera and starts recording.
- A recording is saved as soon as it stops, including when it is interrupted.
- Screen and video orientation follow the way the phone is held.
- Each note gets a default tag with the creation date and time, e.g. `20.12.2026 14:30`.
- Add and remove your own tags, pick previously used ones, filter the list by tag.
- Tags have their own colours. The most used tags are above the list; All tags opens a searchable cloud where bigger means more used. Several selected tags show the videos that have all of them.
- A calendar selects one day or a range of days; dates and tags work together.
- Thumbnails have a fixed size; tag colours are shown as stripes.
- Settings with a choice of three colour themes (Violet, Ocean, Sunset) or the wallpaper colours on Android 12+.
- A blinking REC indicator while recording.
- Full-screen playback and deletion.
- Storage on the phone (Room for metadata, video files in the app's internal storage).
- Optional account: upload, synchronisation between phones, transcripts, automatic tags and search in transcripts.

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
3. Install the app and grant camera and microphone access.

## Signing

Run `bash scripts/setup-signing.sh` once. It creates a permanent key, stores it in GitHub Secrets
and starts a new build. Until then builds are signed with the CI runner's debug key, and an update
may fail to install over an older build. Uninstalling the app deletes all recordings.
