# Status and next steps

Written 2026-12-22, updated at the end of the same day. A new session starts here, then reads `decision-log.md`
(D-001 to D-019). Global rules (language, no trial and error, formats) are in `~/.claude/CLAUDE.md` and the memory notes.

## Where to start
**Goal now: an MVP the user can test on the phone (D-020).** Open decisions 1, 2, 3, 4, 6 do not block it.
Server, app synchronisation and Terraform are written on the branch `feature/backend-mvp`. What is left:

1. The user provides the access listed under "Needed from the user before deployment".
2. Deploy by `infra/README.md`. Nothing there has been run against Google Cloud yet.
3. Set the repository variables `SERVER_URL`, `FIREBASE_*` and `GOOGLE_WEB_CLIENT_ID`, and give the user the pre-release build.
4. Test transcription and tags on real recordings (`gpt-transcribe`, `gpt-6-luna`).
5. Go through the open decisions with the user, one at a time; record each answer in `decision-log.md`.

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
| 9 | Personal analytics (D-018) | Concept in `docs/research/personal-analytics-concept.pdf`. Open: user review; merge into the design PDF; mood emoji set; model that extracts mood, entities and topics |
| 10 | Geolocation (D-019) | Required by the user; the design has the location fields (coarse by default). Not implemented in the app or the server; precision default not confirmed |

## Needed from the user before deployment
- `gcloud auth login`.
- A Google Cloud project with billing.
- An OpenAI API key, to be put into Secret Manager by the user (never pasted into chat).
- A Google Play developer account (for subscriptions); an Apple developer account later.

## State of the code
- Pull request 5 (skeleton) is merged. Current work: branch `feature/backend-mvp`, decisions D-021 to D-023.
- `backend/`: API and worker, see `backend/README.md`. Accounts, videos, resumable upload, playback, tags, changes feed,
  processing (audio, thumbnail, transcript, tags), search, account deletion, daily maintenance.
  Not implemented: plans, subscriptions and quotas (D-020), rate limiting, tag rename and merge, restore of a deleted
  video, search by place, deletion of the Identity Platform user, mood and insights (D-018).
- `app/`: Google sign-in, background synchronisation, AI consent, transcript, notes from other phones,
  search in transcripts.
  Not implemented: geolocation (D-019), account deletion in the settings.
- `infra/`: Terraform for all cloud resources; validated, not applied.
- Not verified without cloud access: Google sign-in, Cloud Storage, Cloud Tasks, Cloud SQL and real OpenAI answers.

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
