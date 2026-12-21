# Status and next steps

Written 2026-12-22, updated at the end of the same day. A new session starts here, then reads `decision-log.md`
(D-001 to D-019). Global rules (language, no trial and error, formats) are in `~/.claude/CLAUDE.md` and the memory notes.

## Where to start
**Goal now: an MVP the user can test on the phone (D-020).** Open decisions 1, 2, 3, 4, 6 do not block it.
MVP steps: PostgreSQL storage, Identity Platform token verification, upload to Cloud Storage, deploy to Cloud Run,
processing (audio, transcript, tags), Android app sync. Cloud access from the user is needed before the deploy step.

1. Go through the open decisions below with the user, one at a time, in this order.
2. Record each answer in `decision-log.md`.
3. Update the design document (source `docs/backend-design/build_pdf.py`, output `docs/backend-design.pdf`).
4. Then implement PostgreSQL storage in `backend/` (proposed by the agent, not yet approved by the user).

## Open decisions
| # | Question | State and agent's recommendation |
|---|---|---|
| 1 | Sales only in the phone apps, or a website funnel too? | Postponed (D-020), not needed for the MVP. D-014 says phones only. Recommended: model both, build in-app purchase first, the website when advertising starts |
| 2 | Review the first design of our own accounts and subscriptions module | D-017; design document section 12. Confirm the assumption that sign-in stays on Identity Platform |
| 3 | Plan contents: limits (storage, AI minutes), prices, trial period | Proposed to start with "Free" and "Paid"; not confirmed |
| 4 | Admin interface for plans and accounts | API only at first, or a web page; not discussed |
| 5 | Database with a standby, and then Google Cloud or AWS | D-005 and D-006 need review (D-012). Fixed cost with a standby: about $63 AWS, $102 Google. Recommended: a standby for a paid service |
| 6 | Sign in with Apple next to Google | Needed for the iPhone app under Apple guideline 4.8 (or an equivalent service); not confirmed |
| 7 | Tag model | The agent chooses by price and language support (D-004) |
| 8 | Exact US region | USA decided (D-016); proposed `us-central1` |
| 9 | Personal analytics (D-018) | Concept in `docs/research/personal-analytics-concept.pdf`. Open: user review; merge into the design PDF; mood emoji set; model that extracts mood, entities and topics |
| 10 | Geolocation (D-019) | Required by the user; the design has the location fields (coarse by default). Not implemented in the app or the server; precision default not confirmed |

## Needed from the user before deployment
- `gcloud auth login`.
- A Google Cloud project with billing.
- An OpenAI API key, to be put into Secret Manager by the user (never pasted into chat).
- A Google Play developer account (for subscriptions); an Apple developer account later.

## State of the code
- Repository `video-diary`, branch `feature/backend-skeleton`, committed and pushed; pull request 5 is open
  (https://github.com/andrii-tarantsov/video-diary/pull/5). Its CI result was not read at the end of the session: read it first.
  Do not merge without the user's approval. No implementation beyond the skeleton was started; the next session starts the MVP steps.
- `backend/`: Kotlin/Ktor skeleton with `/healthz`, create/list/get of `/v1/videos`, 5 passing tests.
  Records are in memory. The running server rejects every token.
  Run tests: `./gradlew -p backend test`.
- `.github/workflows/build-apk.yml`: server test job added; not yet run on GitHub.
- `CLAUDE.md`: rule to keep the decision log.
- The design PDF covers transcription and Google Cloud. Section 12 is the first design of accounts,
  plans and subscriptions (not reviewed by the user). The iPhone app and Sign in with Apple are only mentioned there.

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
- Backend checks: `./gradlew -p backend test` (5 tests pass, 2026-12-22). `colima` was running at the end of the session.
