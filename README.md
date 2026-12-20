# Video Diary

A simple Android proof of concept: record a short video and save it to a diary with tags.

## Features

- Record video inside the app (camera + microphone).
- Each saved note gets a default tag with the creation date and time, e.g. `20.12.2026 14:30`.
- Add and remove your own tags; filter the list by tag.
- View and delete notes.
- Storage on the phone (Room for metadata, video files in the app's internal storage).

## Architecture for a future server

All data access goes through the `NoteRepository` interface
(`app/src/main/java/dev/videodiary/data/NoteRepository.kt`). Right now it is implemented by
`LocalNoteRepository`. To add a server:

1. Implement `RemoteNoteRepository` with the same interface.
2. Use the `remoteId` column in the `video_notes` table to link notes to server records.
3. Swap the repository in `AppContainer` (or combine local and remote repositories).

## Stack

Kotlin, Jetpack Compose (Material 3), CameraX, Room, Media3 (ExoPlayer), Coil.

## Build

The APK is built by GitHub Actions (`.github/workflows/build-apk.yml`) on every push to `main`.
Each build is published under **Releases**. The latest version is always available at:

`https://github.com/andrii-tarantsov/video-diary/releases/latest/download/video-diary.apk`

Local build (requires Android Studio, or Gradle 8.9 and JDK 17):

```bash
gradle :app:assembleDebug
```

## Install on a phone

1. Open the APK link in the phone's browser.
2. Allow installs from the browser if Android asks.
3. Install the app and grant camera and microphone access.

The APK is signed with the debug key. If a build from a different runner is installed over an
older one, the update may fail; in that case uninstall the old version first.
