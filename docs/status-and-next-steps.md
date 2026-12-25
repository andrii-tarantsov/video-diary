# Status and next steps

Written 2026-12-22, updated 2026-12-23 at the close of a session. A new session starts here, then reads
`decision-log.md` (D-001 to D-071). Global rules (language, no trial and error, formats) are in `~/.claude/CLAUDE.md`
and the memory notes.

## Where to start
**Goal: an MVP the user tests on the phone (D-020).** It is deployed (D-024) and on the branch `feature/backend-mvp`
(pull request 6, not merged). The user installs pre-release builds and reports what to change.

- Latest builds (2026-12-24 and 25): processing ways A to E with telemetry and developer mode (D-060 to D-062), the town
  as a tag (D-063, confirmed on the phone), noise reduction switch (D-064, not yet compared by the user), then the
  interface requests D-065 to D-068, then the reason for the mood and the mood in the row of tags (D-069, D-070), deletion of local copies (D-071). The APK link is on pull request 6's latest pre-release.
- Open: in way D a silent recording gives NO_SPEECH_DETECTED; D is not yet measured on the phone with speech. In ways
  C, D, E the server repeats the processing and replaces the phone's tags (fix offered, not approved). The status
  lines under the tags are still text (replacing them with icons offered). On the emulator the right edge of the
  full-screen button is clipped by the video frame.
- Server: image `5db23bb` deployed on 2026-12-23 (API and worker), with migration V6 (more moods).
- Merge only after the user approves the build.

## Waiting for the user's answer
| # | Question | Context |
|---|---|---|
| B | The set of moods beyond the five: keep the twelve chosen by the agent, or all face emoji from Unicode's "Smileys & Emotion" group? Send mood as a text code or a number? | User: "we will think tomorrow"; D-043 |
| C | Remove the row numbers `[0]`, `[1]` of the folder rows in the Cockpit look? | They are decoration only; the user is thinking |
| D | Remove the heading "All tags (N)" on the Tags view? | It only shows the number of tags |
| E | Exact location by default? | Now approximate; the instrument then shows 2 decimals |
| F | Should a filter or search open the calendar months by itself? | Now closed (D-040) |

## Second camera (picture in picture)
- Switched on and off during a recording (D-051), verified on the emulator only. To check on the phone
  (Pixel 10a): position and dragging of the window, mirroring of both pictures, landscape, sound, pause,
  battery use and heat.

## Planned
- On-device transcription (English): `docs/research/on-device-transcription.pdf`. Proposed: a test build that
  measures time and quality on the phone. Waiting for the user's decision.
- RAG search: `docs/research/rag-search-research.pdf`. Proposed: a retrieval quality test on invented
  recordings. Waiting for the user's decision.
- Faster tags: research in `docs/research/tag-latency-research.pdf` (2026-12-23). Recommended: send the audio
  first and return the tags in the same response. Waiting for the user's decision.
- Open for discussion: start the upload after the user leaves the player screen (or after a delay); foreground
  upload; on-device transcription on Android.
- iPhone app: try the built-in Speech framework for transcription first (D-028).
- Ideas the user asked to keep for later: voice control; more looks besides Classic and Cockpit; Quick Settings tile.

## Open decisions
| # | Question | State and agent's recommendation |
|---|---|---|
| 1 | Sales only in the phone apps, or a website funnel too? | Postponed (D-020), not needed for the MVP. D-014 says phones only. Recommended: model both, build in-app purchase first, the website when advertising starts |
| 2 | Review the first design of our own accounts and subscriptions module | D-017; design document section 12. Confirm the assumption that sign-in stays on Identity Platform |
| 3 | Plan contents: limits (storage, AI minutes), prices, trial period | Proposed to start with "Free" and "Paid"; not confirmed |
| 4 | Admin interface for plans and accounts | API only at first, or a web page; not discussed |
| 5 | Database with a standby, and then Google Cloud or AWS | D-005 and D-006 need review (D-012). Fixed cost with a standby: about $63 AWS, $102 Google. Recommended: a standby for a paid service |
| 6 | Sign in with Apple next to Google | Needed for the iPhone app under Apple guideline 4.8 (or an equivalent service); not confirmed |
| 7 | Quality of the tags on real recordings | `gpt-6-luna` is implemented (D-022); not tested systematically |
| 8 | Confirm the US region | Deployed in `us-central1` (agent's proposal, D-016 and D-024); not explicitly confirmed |
| 9 | Personal analytics (D-018) | Concept in `docs/research/personal-analytics-concept.pdf`. Open: user review; merge into the design PDF; model that extracts mood, entities and topics |

## Before other people use the app
- Turn off the processing log, which holds diary content (`keep_processing_log = true` in `infra/terraform.tfvars`, D-026).
- Decide on consent or an opt-out for the technical log (D-029).
- Decide on consent for using the detected mood (D-027). The analytics concept proposes a separate opt-in; the app
  covers mood with the general consent to OpenAI processing.
- Legal review (design document, section 7).
- Write and check the procedure for restoring the database from a backup.

## Cloud project
`design-deploy-2026-12` (region `us-central1`). Access on this computer: `gcloud` signed in by the user.
The OpenAI key is in Secret Manager (`openai-api-key`). The Terraform state is in the bucket `design-deploy-2026-12-tfstate`.
The server is deployed by GitHub Actions on a push to `main` (D-047, `infra/README.md`). The job has not run yet: it
runs for the first time when pull request 6 is merged; check its result then.
A Google Play developer account is needed later (subscriptions), an Apple developer account after that.

## State of the code
- Pull request 5 (skeleton) is merged. Current work: branch `feature/backend-mvp`, decisions D-021 to D-045. Admin page at `<api_url>/admin` (D-026) with the technical log of the app (D-029), mood (D-027).
- `backend/`: API and worker, see `backend/README.md`. Accounts, videos, resumable upload, playback, tags, changes feed,
  processing (audio, thumbnail, transcript, tags), search, account deletion, daily maintenance.
  Not implemented: plans, subscriptions and quotas (D-020), rate limiting, tag rename and merge, restore of a deleted
  video, search by place, deletion of the Identity Platform user, insights (D-018).
- Android app in layers, one Gradle module each (D-032): `domain`, `data`, `capture`, `design`, `ui`, `app`.
  Google sign-in, background synchronisation, AI consent, transcript, notes from other phones,
  search in transcripts, account deletion.
  Not implemented: search by location (D-036).
- `infra/`: Terraform for all cloud resources, applied on 2026-12-23.
- Verified on the deployed system with the user's phone: Google sign-in, upload, processing, transcript, tags.
  Not verified: sign-in on the admin page, firing of the alerts.
- Open topic (user, 2026-12-22): faster results and more accurate transcription.

## Local tools (installed 2026-12-22)
Docker CLI with Colima (`colima start` after a reboot), PostgreSQL image `postgres:17-alpine`,
Google Cloud CLI, Terraform 1.17.3, ffmpeg 9.1. PDFs are built with reportlab. The system Python is 3.9, so use the pinned version:
`python3 -m venv /tmp/pdfenv && /tmp/pdfenv/bin/pip install -r docs/research/requirements.txt`, then
`/tmp/pdfenv/bin/python docs/backend-design/build_pdf.py` and
`cd docs/research && /tmp/pdfenv/bin/python build_research_pdfs.py` (`pypdfium2` renders pages to PNG for a visual check).

## Working agreements (user, 2026-12-22)
- Format: research for the user to read is a PDF in `docs/research/`; decisions, the decision log and handoffs are Markdown.
  The backend design stays a PDF.
- The user reads on the move and often dictates, so words arrive garbled: ask when unsure. Show pictures by opening them
  in the browser pane or by a GitHub link; files sent to the chat were not visible to the user.
- The user is impatient with long answers: act first, report briefly, ask one question at the end as its own paragraph.
- Google Play and the Apple App Store are called "marketplace" in chat and documents; nothing Russian is mentioned anywhere.
- Git: commit every change at once (user rule); `screenshots/` and `smoke-result.txt` are ignored local test output.
  Merge only after the user approves the build.
- Backend checks: see `backend/README.md`. The test database is the container `video-diary-test-db`.

## Processing variants and search (2026-12-23, D-056 to D-058)
- In the app: ways A to E (Settings, "How tags are made"), the time from Stop to tags per recording, and
  answers to questions ("Search or ask", button "Answer my question"). Diagrams: `docs/processing-variants.pdf`.
- The server of this branch is deployed (image tag `8d1c6d1`), before the merge.
- Way D works on top of CameraX 1.8.0-alpha01 (D-059). On the emulator ML Kit answers "not available on this
  device" (error 8) and the failure is listed with the recording.
- Not tried on a phone: the recognizers (ML Kit, system), the ChatGPT sign-in, the Google embedding model.

