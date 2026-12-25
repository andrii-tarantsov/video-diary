# Instructions for agents

This app was created with android-toolkit (`~/projects/android-toolkit`, see its CLAUDE.md).

- Build: `./gradlew assembleDebug`
- Tests on the local emulator: `~/projects/android-toolkit/bin/test-on-emulator.sh`
- Changes go through a pull request into `main`. GitHub Actions runs the unit and server tests and publishes a pre-release APK
  (the emulator test runs only locally, so run it before the pull request is updated);
  give the user its download link. Merge only after the user approves the build on the phone;
  the merge publishes the release.
- Never change the signing key: installed copies could no longer be updated.
- Commit every change to the current branch as soon as it is made, in small commits, so that any step can be rolled back.
  Do not wait for the user to ask. Pushing and pull requests follow the standard cycle.
- Record every product or technical decision, with its reasoning and alternatives, in `docs/decision-log.md`
  as soon as it is made.
- At the start of a session read `docs/status-and-next-steps.md`, and keep it up to date.
- Give interactive elements a `contentDescription` or visible text; UI tests rely on it.
- Verify a change on the emulator, including screenshots, before reporting it as done.

## This app
- The server is deployed by merging into `main`. A hand deployment from a branch is for a phone test only, one branch
  at a time (`infra/README.md`).
- Application id `dev.videodiary`, repository `andrii-tarantsov/video-diary`, APK file `video-diary.apk`.
- The Help screen shows the version and build number (`versionCode` = GitHub Actions run number).
- The full cycle (requirements, branch, emulator test, pull request, pre-release, merge, release) is in `~/projects/android-toolkit/CLAUDE.md`, section "Standard cycle".
- Layers are Gradle modules (`docs/decision-log.md`, D-032). Do not add dependencies between them that the table there
  does not list: `ui` must not use `data`; `design` must not use `domain`.
