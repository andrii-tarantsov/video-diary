# Status and next steps

Written 2026-12-22, updated at the end of the same day. A new session starts here, then reads `decision-log.md`
(D-001 to D-044). Global rules (language, no trial and error, formats) are in `~/.claude/CLAUDE.md` and the memory notes.

## Where to start
**Goal now: an MVP the user can test on the phone (D-020).** It is deployed (D-024) and on the branch
`feature/backend-mvp` (pull request 6). What is left:

1. The user installs the pre-release APK, signs in with Google, turns on transcripts and records a video.
2. Check the upload, transcript and tags in the service logs; judge the quality on real recordings.
3. The scheduled maintenance job ran successfully when started by hand (2026-12-22 00:54 UTC).
4. Merge pull request 6 after the user approves the build.
5. Go through the open decisions with the user, one at a time; record each answer in `decision-log.md`.

## Planned
- Open for discussion: start the upload after the user leaves the player screen (or after a delay); foreground
  upload; on-device transcription on Android.
- Technical log of the app: admin page, "App log" (D-029).
- iPhone app: try the built-in Speech framework for transcription first (D-028).
- Picture-in-picture recording (user request, 2026-12-22): record the front and back cameras at the same time, one
  in a large view and one in a small window, as in a video call, and let the user swap them. Feasibility not studied.

## Open decisions
| # | Question | State and agent's recommendation |
|---|---|---|
| 1 | Sales only in the phone apps, or a website funnel too? | Postponed (D-020), not needed for the MVP. D-014 says phones only. Recommended: model both, build in-app purchase first, the website when advertising starts |
| 2 | Review the first design of our own accounts and subscriptions module | D-017; design document section 12. Confirm the assumption that sign-in stays on Identity Platform |
| 3 | Plan contents: limits (storage, AI minutes), prices, trial period | Proposed to start with "Free" and "Paid"; not confirmed |
| 4 | Admin interface for plans and accounts | API only at first, or a web page; not discussed |
| 5 | Database with a standby, and then Google Cloud or AWS | D-005 and D-006 need review (D-012). Fixed cost with a standby: about $63 AWS, $102 Google. Recommended: a standby for a paid service |
| 6 | Sign in with Apple next to Google | Needed for the iPhone app under Apple guideline 4.8 (or an equivalent service); not confirmed |
| 7 | Tag model | `gpt-6-luna` chosen by the agent (D-022); quality to be tested on real recordings |
| 8 | Exact US region | USA decided (D-016); proposed `us-central1` |
| 9 | Personal analytics (D-018) | Concept in `docs/research/personal-analytics-concept.pdf`. Open: user review; merge into the design PDF; model that extracts mood, entities and topics |
| 10 | Geolocation (D-019, D-036) | Implemented: saved with each recording and shown above the video. Precision default (approximate) not confirmed |

## Cloud project
`design-deploy-2026-12` (region `us-central1`). Access on this computer: `gcloud` signed in by the user.
The OpenAI key is in Secret Manager (`openai-api-key`). The Terraform state is local, in `infra/`.
A Google Play developer account is needed later (subscriptions), an Apple developer account after that.

## State of the code
- Pull request 5 (skeleton) is merged. Current work: branch `feature/backend-mvp`, decisions D-021 to D-027. Admin page at `<api_url>/admin` (D-026), mood (D-027).
- `backend/`: API and worker, see `backend/README.md`. Accounts, videos, resumable upload, playback, tags, changes feed,
  processing (audio, thumbnail, transcript, tags), search, account deletion, daily maintenance.
  Not implemented: plans, subscriptions and quotas (D-020), rate limiting, tag rename and merge, restore of a deleted
  video, search by place, deletion of the Identity Platform user, insights (D-018).
- Android app in layers, one Gradle module each (D-032): `domain`, `data`, `capture`, `design`, `ui`, `app`.
  Google sign-in, background synchronisation, AI consent, transcript, notes from other phones,
  search in transcripts, account deletion.
  Not implemented: search by location (D-036).
- `infra/`: Terraform for all cloud resources, applied on 2026-12-22.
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
- The user is impatient with long answers: act first, report briefly, ask one question at the end as its own paragraph.
- Google Play and the Apple App Store are called "marketplace" in chat and documents; nothing Russian is mentioned anywhere.
- Git: commit every change at once (user rule); `screenshots/` and `smoke-result.txt` are ignored local test output.
  Merge only after the user approves the build.
- Backend checks: see `backend/README.md`. The test database is the container `video-diary-test-db`.
