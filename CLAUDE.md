# Instructions for agents

This app was created with android-toolkit (`~/projects/android-toolkit`, see its CLAUDE.md).

- Build: `./gradlew assembleDebug`
- Tests on the local emulator: `~/projects/android-toolkit/bin/test-on-emulator.sh`
- Changes go through a pull request into `main`. GitHub Actions tests it and publishes a pre-release APK;
  give the user its download link. Merge only after the user approves the build on the phone;
  the merge publishes the release.
- Never change the signing key: installed copies could no longer be updated.
- Give interactive elements a `contentDescription` or visible text; UI tests rely on it.
- Verify a change on the emulator, including screenshots, before reporting it as done.

## This app
- Application id `dev.videodiary`, repository `andrii-tarantsov/video-diary`, APK file `video-diary.apk`.
- The Help screen shows the version and build number (`versionCode` = GitHub Actions run number).
- The full cycle (requirements, branch, emulator test, pull request, pre-release, merge, release) is in `~/projects/android-toolkit/CLAUDE.md`, section "Standard cycle".
