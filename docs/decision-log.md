# Decision log

Every product and technical decision is recorded here with its reasoning. New entries are added at the end.
An accepted entry is not rewritten: a later entry supersedes it and both say so.

Fields: **Decided by** (user, or agent for a choice made during implementation), **Why**, **Alternatives**,
**Consequences**. If a reason was not stated, the entry says so.

## D-001. A backend is needed (2026-12-22, accepted)
- **Decided by:** user.
- **Decision:** design and implement a backend for Video Diary.
- **Why:** the user's reason was not stated. Context: the app stores everything only on the phone, and
  automatic tags from speech were under discussion.

## D-002. First stage scope (2026-12-22, accepted)
- **Decided by:** user, confirming the agent's proposal.
- **Decision:** Google sign-in, video upload from the phone, synchronisation between devices, transcript,
  3-7 automatic tags. AI processing is off by default and the user turns it on.
- **Why:** corresponds to phases 0-2 of the draft design. AI is off by default because diary content is sensitive.

## D-003. Transcription with OpenAI gpt-transcribe (2026-12-22, accepted)
- **Decided by:** user. The user's own reason was not stated.
- **Decision:** the server extracts the audio track and sends it to `gpt-transcribe`. Video is not sent to the model.
- **Facts at the time:** $0.0045 per audio minute. It is a listed replacement for `whisper-1`, which costs
  $0.006 and is shut down on 2027-02-26. Input files up to 25 MB. The guide does not list supported languages.
- **Alternatives:** audio to Gemini 3.5 Flash-Lite (estimated $0.06 per user per month at 30 minutes, against
  about $0.16 for the chosen path; this was the agent's earlier recommendation); video to Gemini ($0.10-0.21);
  AssemblyAI Universal-2 ($0.10); Whisper on the phone (no API fee; speed and quality not checked).
- **Consequences:** timed segments are not available in the first version (see D-009). Quality on real
  recordings has to be tested.

## D-004. Tags are extracted from the transcript in a separate step (2026-12-22, accepted)
- **Decided by:** follows from D-003; `gpt-transcribe` returns text only.
- **Model:** not chosen. The agent chooses it by price and language support (confirmed by the user).

## D-005. Google Cloud, not AWS (2026-12-22, accepted)
- **Decided by:** user.
- **Criteria set by the user:** price, reliability, service availability. Ease of use and prior experience
  do not count.
- **Why (comparison shown before the decision, US regions, fixed cost per month):**
  - smallest database in one zone: Google about $9 (no database SLA), AWS about $49 (SLA 99.5%);
  - database with a standby, SLA 99.95%: Google about $102, AWS about $63.
  - Server SLA 99.95% on both; object storage 99.9% on both. Actual outage history was not compared.
- **Alternatives:** AWS (ECS Fargate or Lambda, S3, RDS, Cognito, SQS). AWS App Runner is closed to new customers.
- **Consequences:** Cloud Run, Cloud Storage, Cloud SQL, Identity Platform, Cloud Tasks.

## D-006. Smallest database without a standby (2026-12-22, accepted)
- **Decided by:** user, confirming the agent's proposal.
- **Why:** lowest fixed cost at the start.
- **Consequences:** Google's SLA does not cover shared-core or single-zone Cloud SQL instances.

## D-007. Server in Kotlin with Ktor, in `backend/` of this repository (2026-12-22, accepted)
- **Decided by:** user, confirming the agent's proposal.
- **Why:** the draft design proposed it; no comparison with other stacks was made.
- **Implementation choices (agent):** Ktor 3.6.3; Kotlin 2.3.21 (the version Ktor 3.6.3 is built with,
  compatible with the Gradle 8.9 wrapper); separate Gradle build in `backend/`.

## D-008. Tags in the language of the recording (2026-12-22, accepted)
- **Decided by:** user.
- **Why:** the user considers it self-evident. The spoken language is detected by the model.
- **Consequences:** the same subject recorded in two languages gets two different tags.

## D-009. No jump to a moment from search in the first version (2026-12-22, accepted)
- **Decided by:** user, confirming the agent's proposal.
- **Why:** OpenAI's guide shows timestamps only with models that are being shut down.
- **Consequences:** search finds a video, not a position in it.

## D-010. Skeleton choices (2026-12-22, made by the agent, not yet reviewed)
- Records are kept in memory until PostgreSQL storage is written.
- The running server rejects every token until Identity Platform verification is written.
- Creation is idempotent by a client-generated UUID, as in the draft design.
- Server tests run in CI, and a release depends on them.

## Earlier decisions of the app (recorded in the repository before this log)
- **Storage behind `NoteRepository`**, with `uuid`, `updatedAt`, `deletedAt`, `remoteId`: to add a server later
  (README).
- **Front camera by default:** a diary is recorded while looking at the screen (code comment).
- **Activity is not recreated on rotation:** so that a recording is not interrupted (manifest comment).
- **Permanent signing key:** otherwise an update may fail to install over an older build (README).
- **Pull request, pre-release, approval on the phone, then release:** the standard cycle of android-toolkit.
  The reason is not recorded there.

## D-011. Local Docker is Docker CLI with Colima (2026-12-22, accepted)
- **Decided by:** agent; the user asked to install Docker.
- **Why:** works from the command line and needs no graphical application or Docker Desktop license acceptance.
- **Alternatives:** Docker Desktop.
- **Consequences:** `colima start` must be run after a reboot before using Docker.

## D-012. The service is commercial: plans and subscriptions are part of the data model (2026-12-22, accepted)
- **Decided by:** user.
- **Decision:** introduce a plan ("package") entity that groups the available features, plus subscription management
  and whatever else commercial multi-user operation needs. The expected number of users is from 1000 up.
  The work has to be done to a professional standard.
- **Why:** the product is to be run commercially.
- **Consequences:** the data model is extended before it is implemented. D-006 (database without a standby, no SLA)
  has to be reviewed, and with it the comparison behind D-005: with a standby database the fixed cost was about
  $63 on AWS and $102 on Google Cloud. Both reviews are open.

## D-013. An iPhone app follows the Android app (2026-12-22, accepted)
- **Decided by:** user.
- **Decision:** the server, the data model and the subscription design must serve iOS as well. Android comes first
  and is used to work the product out.
- **Why:** the product will also be released for iPhone.
- **Consequences:** the API stays platform-neutral; purchases from more than one store map to one account and plan;
  sign-in has to satisfy Apple's rules.

## D-014. Subscriptions are sold only in the phone apps (2026-12-22, accepted)
- **Decided by:** user. The reason was not stated.
- **Decision:** no subscription sales on a website. Purchases go through Google Play, and later through Apple.
- **Consequences:** no web payment provider (Stripe, Paddle) is needed. D-013 applies.

## Note on D-014 (2026-12-22, under review)
After D-014 the user raised web-to-app funnels (advertisement, landing page, payment on the web, then the app).
The agent proposed "phones first, website later". The user has not decided. D-014 stays in force until then.
The open decisions are listed in `docs/status-and-next-steps.md`.

## D-015. One region at the start; a separate database for each further region (2026-12-22, accepted)
- **Decided by:** user (the approach); agent (Europe, the exact region is chosen by price).
- **Why:** further regions can be added later, so the choice need not be settled for all users now.
- **Consequences:** every user record stores its region. Each added region has its own database and storage,
  and its own monthly fixed cost.
- **Later:** the region choice is superseded by D-016.

## D-016. The first region is in the USA (2026-12-22, accepted; supersedes the region choice in D-015)
- **Decided by:** user.
- **Why:** the target paying market is the USA.
- **Decision:** start in a US region. The agent proposes `us-central1` (Iowa), the region the design prices are based on.
- **Consequences:** the rest of D-015 stands. Apple allows links to web payment in US storefront apps, which
  matters for the open question about a website funnel.

## D-017. Own user and subscription management behind adapters (2026-12-22, accepted)
- **Decided by:** user.
- **Why:** nothing was found to prevent designing our own now; adapters keep a later move to a third-party
  service relatively easy.
- **Alternatives:** Superwall, Apphud, Qonversion, Adapty, RevenueCat, Stigg (compared the same day).
- **Consequences:** first design in section 12 of the design document. No subscription service is adopted now.
  Agent's assumption, to be confirmed: sign-in itself stays on Identity Platform behind an adapter.

## D-018. Mood is one overall value per video, with no supporting phrase (2026-12-22, accepted in part)
- **Decided by:** user, for these two points: the model gives only the overall mood of a video, and no phrase
  that supports the label is stored.
- **Proposed by the agent, not explicitly confirmed by the user:** the mood is derived from the transcript text,
  not from video or voice; the user can also set a mood with one tap, and the user's choice takes precedence.
- **Why (agent):** the user's example questions are stated in words; video would have to be sent to a model
  (D-003 sends audio only to speech-to-text).
- **Alternatives:** facial expression from video; tone of voice from audio (not researched).
- **Consequences:** `videos.mood_model`, `videos.mood_user`; entities and topics in `video_insights`.
  Concept in `docs/research/personal-analytics-concept.pdf`. Not yet in the design document.
- **Later:** extended by D-027 and D-043.

## D-019. Geolocation is required (2026-12-22, accepted as a requirement)
- **Decided by:** user, in the first message of the session (geolocation must be added); details by the agent.
- **Proposed by the agent, not confirmed:** store latitude, longitude, a precision flag and a place name per video;
  default precision coarse (coordinates rounded to 2 decimals, about 1.1 km); exact only if the user opts in;
  search near a point; location is part of the tag input.
- **Consequences:** fields exist in the design (`videos.lat`, `lon`, `precision`, `place_name`); the app and the
  server do not implement them yet.
- **Later:** implemented by D-036.

## D-020. MVP without a website funnel and without billing (2026-12-22, accepted)
- **Decided by:** user. The user asked whether the MVP is possible without the website question; the agent answered yes.
- **Decision:** the MVP is the scope of D-002 (Google sign-in, upload, synchronisation, transcript, 3-7 automatic tags,
  AI off by default), tested by the user on the phone. Subscription sales, plans enforcement and the website funnel
  are not part of the MVP. D-014 stays in force; the website question is postponed.
- **Why:** the open question about sales channels does not block any MVP work.
- **Consequences:** open decision 1 in `status-and-next-steps.md` is postponed, not answered. To test on a phone the server
  must run in Google Cloud: the user has to provide `gcloud auth login`, a project with billing and an OpenAI API key
  (stored by the user in Secret Manager).

## D-021. Server implementation choices for the MVP (2026-12-22, made by the agent, not yet reviewed)
- **Database access:** JDBC with HikariCP; Flyway applies SQL migrations at start. No ORM. Tests run on a real PostgreSQL 17.
- **Accounts:** tables `accounts` and `identities` from section 12 of the design are used from the start instead of `users`.
  Plans, subscriptions and quotas are not implemented (D-020).
- **Tokens:** verified with a JWT library by the rules of the Firebase documentation; revocation is not checked.
- **Processing:** Cloud Tasks calls a separate worker service made from the same image. Up to 5 attempts; finished steps
  are not repeated. ffmpeg reads the original through a signed URL, so a file of up to 2 GiB is not copied into memory.
- **Health check path** is `/health`: Google recommends avoiding paths that end in `z` on Cloud Run.
- **Known limit:** automatic tags are not produced for a transcript the model declines; the video then has no automatic tags.

## D-022. Tag model gpt-6-luna (2026-12-22, made by the agent under D-004)
- **Why:** the lowest price in OpenAI's current model list ($0.10 input, $0.50 output per 1M tokens), Structured Outputs
  are supported, and it uses the same API key as the transcription. OpenAI describes its latest models as multilingual;
  Ukrainian is not named on the pages read. Requests are sent with `store: false`.
- **Alternatives:** gpt-6.1-terra ($1 / $5), Gemini 3.5 Flash-Lite (estimate in the design document; needs a second provider).
- **Consequences:** tag quality on real recordings has to be tested.

## D-023. App synchronisation choices for the MVP (2026-12-22, made by the agent, not yet reviewed)
- **Notes stay local first:** recording works without an account; signing out keeps the videos on the phone.
- **One account per phone:** notes synchronised with one account are not sent to another one; the app shows a message.
- **Tags changed on both sides are merged** (three-way, against the last common state), so automatic tags do not remove
  the user's tags.
- **Uploads use Wi-Fi only by default;** the user can change it in the settings.
- **Background work:** WorkManager without a foreground service. An upload that the system stops continues from the last
  stored byte. A foreground service would need a permanent notification and is limited to 6 hours a day on Android 15.
- **AI consent:** a dialog names OpenAI and the data that is sent. Consent applies to new recordings; an older video is
  processed when the user taps "Create transcript".
- **Server configuration** comes from build variables. A build without them works on the phone only.

## D-024. Deployment of the MVP (2026-12-22)
- **Project** `design-deploy-2026-12`, created by the user; **region** `us-central1` (agent's proposal under D-016).
- **Sign-in:** Identity Platform with the Google provider. Firebase was added to the project (approved by the user):
  it creates the OAuth clients for the app, so no client secret is handled by hand.
- **Image builds:** Cloud Build (`infra/cloudbuild.yaml`), which produces linux/amd64 without an emulated build on the Mac.
- **OpenAI key:** the user put it into Secret Manager; without it the worker processes videos but skips transcripts and tags.

## D-025. Monitoring and visible processing state (2026-12-22, requested by the user)
- **Alerts by email** (user's request after the first transcription failed on an empty OpenAI balance): log match on
  OpenAI errors, log match on 5xx answers, uptime check of the API. Cloud Monitoring, defined in Terraform.
- **Video screen:** tags are shown over the video with the state of upload and processing, so that the user sees where
  automatic tags appear and that they are on the way (the user found neither obvious).

## D-026. Admin page and processing log (2026-12-22, requested by the user)
- **Purpose (user):** read transcripts and tags on a large screen to judge transcription and tagging quality.
- **Form (agent):** a web page `/admin` served by the API service, Google sign-in in the browser, access for the
  addresses in `ADMIN_EMAILS` with a verified email. **It shows only the signed-in account's own recordings**;
  access to other users' diaries would be a separate privacy decision.
- **Log:** table `processing_log` keeps input, output, model, duration and error of the AI steps while
  `keep_processing_log` is on. It contains diary content, is deleted with the video, and is to be turned off before
  other people use the service. Videos processed earlier have transcript and tags but no log.
- **Search** now sends the text in the request body (POST): request logs keep addresses.

## D-027. Mood in the MVP (2026-12-22, requested by the user; extends D-018)
- **Values** (proposed by the agent, accepted by the user): very good, good, neutral, bad, very bad, shown as faces.
- **Two values are stored per video:** the one detected by the model and the one chosen by the user. The user's choice
  is shown; without it the detected one. The detected value is never overwritten by the user's choice.
- **Reason (user):** the detected mood can later help to follow a person's mental state, for example with depression,
  also when the person marks everything as fine while their words say otherwise. Every change by the user is kept in
  `mood_edits`.
- **Detection:** from the transcript, in the same request as the tags; only with transcripts turned on. No value when
  the words give no basis. Choosing a mood by hand works without transcripts and is synchronised when signed in.
- **Open:** using the detected mood for any wellbeing feature needs its own privacy and consent decision.
- **Later:** the set of moods the user can choose is extended by D-043.

## D-028. iPhone app: try the built-in transcription first (2026-12-22, requested by the user)
- When the iPhone app is built, try to transcribe on the device with Apple's Speech framework, to get results faster.
- **Facts checked 2026-12-22:** `SpeechTranscriber` and `DictationTranscriber` need iOS 26. On macOS 27.3 the list of
  `SpeechTranscriber` has no Ukrainian and no Turkish; `DictationTranscriber` has `uk-UA` and `tr-TR`.
  The lists on an iPhone and the quality of the results are not checked.
- **Alternative:** transcription on the server, as for Android now.

## D-029. Technical log of the synchronisation, and retries without growing pauses (2026-12-22, requested by the user)
- **Reason:** an upload over mobile data took 14 minutes and nothing showed why.
- **Log:** the app records network changes, upload progress every 30 s, errors and stops by Android, with device and
  build. It sends them to our own server (table `client_events`, shown on the admin page, deleted after 30 days) and
  keeps the latest ones on the phone, where "Share technical log" in Settings exports them. No diary content; addresses
  are removed from error texts. Alternative not taken: a third-party analytics or crash service.
- **Before other people use the app:** decide on consent or an opt-out for this log.
- **Retries:** 10 s after a failure, when there is a network, instead of the doubling pause of WorkManager; after 30
  failures in a row every 5 minutes.
- **Open:** Android may stop a background task after 10 minutes; a foreground upload with a notification removes this.

## D-030. One-tap recording (2026-12-22, requested by the user)
- A 1x1 home screen widget and an app shortcut open the record screen; the recording starts by itself (user: it must
  be a single tap). Settings has a button that adds the widget.
- Alternative not taken for now: a Quick Settings tile.
- The new Claude feature for quick widgets makes widgets of the Claude app, so it is not used here.

## D-031. Tag ball, filter by any tag, background colours (2026-12-22, requested by the user)
- "All tags" stays at the right edge of the tag row. It opens a ball of all tags over the upper part of the gallery;
  the videos move below it. The most used tags are bigger and start in the middle; a finger turns the ball.
- The filter shows videos that have at least one of the selected tags (before: all of them).
- Six background colours besides the theme's own, with a variant for the dark mode.
- No sharp corners; screens, panels and lists appear with animations. The video is drawn on a texture view, so that
  it can have rounded corners.
- **Later:** the layout is superseded by D-035; the "All tags" button is changed by D-041 and D-044.

## D-032. Isolated layers in the Android app (2026-12-22, requested by the user)
The user wants to redesign the look without changing the internal events or the work with external services.
Each layer is a Gradle module, so a dependency in the wrong direction does not compile.

| Module | Contents | May use |
|---|---|---|
| `domain` | models, contracts (`NoteRepository`, `SyncService`, `SettingsRepository`), rules; plain Kotlin | nothing of the app |
| `data` | Room, settings, server client, synchronisation, sign-in | `domain` |
| `capture` | camera | nothing of the app |
| `design` | themes, backgrounds, tag colours, motion | nothing of the app |
| `ui` | screens and their state holders (`LibraryViewModel`, `NoteViewModel`, `AccountViewModel`) | `domain`, `design`, `capture` |
| `app` | Application, activity, widget; puts the layers together | all |

- Screens get state and callbacks. Filters, search and account actions are in the state holders.
- A change of colours, shapes or motion is made in `design`; a change of screen layout in `ui`.
- Shapes, paddings and animations written inside single screens stay in `ui`.
- Video playback stays in `ui`, because the player is a part of the screen.
- Alternative: packages in one module. Rejected: nothing stops a wrong import.
- Basis: the Android guide to app architecture (https://developer.android.com/topic/architecture).

## D-033. Plans gate the server copy and AI processing (2026-12-22, accepted)
- **Decided by:** user (features run only if the plan includes them); implementation by the agent.
- **Decision:** the tables `features`, `plans`, `plan_versions`, `plan_features` and `entitlement_overrides` of the
  design document (section 12) are added. Two switches exist: `cloud_sync` and `ai_processing`. The only plan, `free`,
  gives both, because the contents of the paid plans are not decided. The server refuses new videos and uploads
  without `cloud_sync` and runs no AI step without `ai_processing`; `GET /v1/me` lists the features, and the app
  sends nothing and says why. Deletions are always sent.
- **Not done:** subscriptions, purchases, usage limits, an admin function for overrides.

## D-034. Recording works without a network; synchronisation follows (2026-12-22, accepted)
- **Decided by:** user.
- **Decision:** a recording is stored on the phone, and its synchronisation is a WorkManager job that requires a
  network. The app shows that it has no network. Covered by a UI test that records with Wi-Fi and mobile data off.

## D-035. Three views: tags, calendar, by tag (2026-12-22, accepted)
- **Decided by:** user (tags first, tiles grouped by month and week, a separate view grouped by tags); layout by the
  agent. Replaces the cloud that lay over the gallery.
- **Decision:** the app opens with the ball of tags. A bar at the bottom changes between Tags, Calendar and By tag.
  On Tags a button leads to the videos of the selected tags. The first day of a week follows the region of the phone;
  a week that spans two months is split. Grouping rules are in `domain` with unit tests.
- **Later:** the view by tag is superseded by D-038; the always open calendar by D-040.

## D-036. Each recording stores where it was made (2026-12-22, implements D-019)
- **Decided by:** user (the location must be saved); details by the agent.
- **What is stored:** latitude, longitude, a precision flag and the town with the country, on the phone and on the server.
- **Precision:** rounded to 2 decimals (about 1.1 km) unless "Exact location" is on in Settings.
  The default is the proposal of D-019; the user has not confirmed it and asked why it is approximate.
  The reason is privacy: exact points show, for example, the home address. There is no technical limit.
- **Permission:** asked once together with the first recording after installation; a refusal does not block recording.
  Settings has a button to allow it later.
- **Late position:** a short recording can end before the position is known. The note is saved at once, the app
  waits up to 30 seconds more and sends the location with `PATCH /v1/videos/{id}`.
- **Not done:** search near a point, location as input of the automatic tags, location of earlier recordings.

## D-037. Pause and camera switch while recording (2026-12-22, requested by the user)
- Both are buttons beside the stop button and work during a recording; the result is one file without the pauses.
- The recording is persistent in the sense of CameraX (`asPersistentRecording`, experimental API of camera-video),
  which allows rebinding the camera. Alternative: one file per camera, joined afterwards. Rejected: more code.
- A persistent recording ignores lifecycle events, so the screen stops it when the app is left.
- Every new recording starts with the front camera.

## D-038. The view by tag is a list of closed folders (2026-12-22, requested by the user)
- **Decision:** each tag is a row with its number of videos, closed by default; a tap opens or closes it. The rows are
  ordered by number (default) or alphabetically (rules of the phone's language). "No tags" stays last. Open folders and
  the order survive opening a video.
- **Replaces:** the headings of D-035 with all thumbnails always shown.

## D-039. Several skins; first one "Cockpit" (2026-12-22, accepted and implemented)
- **Decided by:** user: several entirely different looks (for example futuristic, space, fairy tale) that a person
  chooses in Settings, each with a thematic background and matching frames. The first one is inspired by the user's
  space-themed terminals. Sketches: `docs/design/cockpit/` (approved by the user).
- **Proposed:** a skin is a set of background, colours, font, shapes, frames, bottom panel and animations in the
  `design` module (`Skin.kt`); screens take these parts from the active skin. Settings, "Look": Classic (default) or
  Cockpit; theme and background apply to Classic only. The 9:16 pictures are fitted to taller screens by stretching
  the window part, so nothing is cut off at the sides.
- **Backgrounds (2026-12-22, approved by the user):** generated with `gemini-nano-banana-3` on Vertex AI in the
  project `design-deploy-2026-12` (`scripts/generate-backgrounds.py`), 9:16, 4K, about USD 0.11 per image. Gemini was
  chosen over the OpenAI image API because billing and sign-in are already in Google Cloud.
- **Later:** the cockpit background picture is replaced by D-042.

## D-040. The calendar is closed by month (2026-12-22, requested by the user)
- **Decision:** the calendar shows one row per month with its number of videos, all closed by default. A tap opens a
  month (weeks and thumbnails); "Expand all" and "Collapse all" act on all months. Open months survive opening a video.
  Search and filters do not open months by themselves.
- **Later:** replaces the open calendar of D-035. The "Expand all" and "Collapse all" buttons became icons (D-044).

## D-041. Only chosen tags are pinned above the lists (2026-12-22, requested by the user)
- Calendar and By tag show the tags that filter the list, and the date chip. The row of most used tags is removed;
  "All tags" stays at the right edge.
- **Later:** "All tags" is removed from Calendar and By tag by D-044.

## D-042. The cockpit's recording screen is an instrument (2026-12-22, accepted by the user)
- **Decision:** see-through panels and a sight over the live camera picture, drawn by the app: the controls and data
  of sketch C, the sight of sketch A (`docs/design/cockpit/record-hud/`). Shown: status and timer, video number,
  date and time, battery, camera, coordinates and place, compass heading (rotation vector sensor), a voice wave and
  level meters from the microphone amplitude. Nothing of it is written into the video.
- **Instead of:** the frame picture of D-039, which looked like a wallpaper. The picture is removed from the app.
- **Left out of the sketches:** small text windows, charts and the radar, which would show no real data.

## D-043. Mood is chosen from a panel that slides out; the user has more moods than the model (2026-12-23)
- **Requested by the user:** the faces do not stay on the screen; a button shows a few common ones and a last button
  that opens more in a see-through layer.
- **Chosen by the agent, to be confirmed:** the common ones are the five of D-018; the further ones are excited, loved,
  grateful, proud, calm, amused, thoughtful, surprised, tired, anxious, angry, sick. The model keeps suggesting one of
  the five, so detected moods stay comparable over time (D-027).
- **Consequences:** migration V6 widens `mood_user`; the server has to be deployed before the app sends a new value.

## D-044. Playback has a full screen button; less text on the lists (2026-12-23, requested by the user)
- A button over the video enters and leaves full screen; full screen shows only the video.
- "All tags" is removed from Calendar and By tag (replaces that part of D-041): the Tags view is one tap away.
- "Expand all" and "Collapse all" are icons (changes D-040).

## D-045. A second camera while recording: not in the app yet (2026-12-23)
- **Requested by the user:** picture in picture, switched on from the upper panel; the front camera alone by default.
- **Tried:** CameraX 1.5.3 composition mode, bound while a persistent recording runs. Binding fails ("The provider's
  size(720x1280) must match the parent(1280x720)"), and going back to one camera then fails too. The documentation
  covers persistent recording for a change from one camera to another only. The code was taken out again.
- **Option, not decided:** bind both cameras from the start and show or hide the small window with
  `ConcurrentCamera.setCompositionSettings` (CameraX 1.7.0), without binding anew. Costs: both cameras run during every
  recording. Not yet checked: whether 1.7.0 builds with the current Android Gradle plugin.

## D-046. The design document holds the design only (2026-12-23, accepted)
- **Decided by:** user, confirming the agent's proposal to correct the documents.
- **Decision:** `backend-design.pdf` no longer contains copies of the status file and of this log. It separates what is
  implemented from what is only designed.
- **Why:** the copies were older than the files and contradicted current rules.

## D-047. The server is deployed from main by GitHub Actions; the Terraform state is in Cloud Storage (2026-12-23, accepted)
- **Decided by:** user, confirming the agent's proposal.
- **Why:** several agents can work in parallel (user). A hand deployment from their branches replaces the other's
  server version, a second working copy has no local state, and there will be no second developer (user).
- **Decision:** a push to `main` deploys the image after the server tests. GitHub signs in by Workload Identity
  Federation with the rights to push the image and update the two services. Terraform stays manual.
- **Alternatives:** hand deployment as before; Terraform run by CI (needs far wider rights, in a public repository).
- **Consequences:** a server change tried on a phone before the merge is still deployed by hand, one branch at a time.
  A separate test environment is not decided.

## D-048. The emulator test runs on the Mac mini only (2026-12-23, accepted)
- **Decided by:** user.
- **Decision:** the emulator smoke test is removed from the GitHub workflow. Agents run it with
  `~/projects/android-toolkit/bin/test-on-emulator.sh`.
- **Why:** the local emulator does the same check, and on GitHub it took about half of the job minutes.
- **Consequences:** nothing on GitHub stops the release of an APK whose emulator test was skipped.

## D-049. The GitHub repository stays public (2026-12-23, accepted)
- **Decided by:** user.
- **Decision:** the repository with the code, the documents and the releases stays public.
- **History:** it was created private and made public on 2026-12-20 (user), so that the APK link opens
  on the phone without a GitHub sign-in.
- **Alternatives:** a private repository (sign-in needed to download the APK, 2,000 free Actions minutes
  and 500 MB of artifact storage a month, smaller runners); private code with a separate public
  repository for releases.
- **Why:** no reason was given.
- **Consequences:** the design, the research and this log are readable by anyone.

## D-050. Picture in picture: the mode is chosen before the recording (2026-12-23, accepted)
- **Later:** choosing the mode before the recording is replaced by D-051.
- **Decided by:** user ("record with two cameras at once, picture in picture"); the details by the agent.
- **Decision:** CameraX 1.5.3 composition mode, both cameras bound before the recording starts, as in the
  reference of `CompositionSettings`. The switch is on the recording screen, is remembered and applies from
  the next recording (during a running one). No camera switching in this mode. The window is 30% of the
  picture, upper left. Each opening of the camera logs `dual_supported` in the technical log.
- **Why:** this scenario is documented. Changing the cameras of a running recording failed (D-045).
- **Alternatives:** CameraX 1.7.0 with both cameras always open and the window shown or hidden (needs
  compileSdk 36 and a newer Android Gradle plugin; behaviour during a recording is not documented).

## D-051. The second camera is switched on during a recording (2026-12-23, accepted; replaces the switching of D-050)
- **Decided by:** user (on the fly; back camera full screen, face in a small window at the lower right,
  movable by finger); the technique proposed by the agent and confirmed.
- **Decision:** CameraX 1.7.0. On a phone that supports it both cameras are bound when the recording screen
  opens; `ConcurrentCamera.setCompositionSettings` shows, hides and moves the pictures. Switching between
  front and back works the same way, without binding anew. The place of the window is remembered.
- **Why:** a change of the composition does not touch the running recording (verified on the emulator).
- **Alternatives:** choosing the mode before the recording (D-050, rejected by the user as inconvenient);
  binding the second camera during a recording (failed, D-045).
- **Consequences:** both cameras run during every recording on such phones, also with one of them hidden:
  more battery use and heat, not measured. Toolchain: compileSdk 36, AGP 8.9.3, Gradle 8.11.1, Kotlin
  2.2.20, Room 2.7.2.

## D-052. One button for all months, in the top bar (2026-12-23, requested by the user)
- **Decided by:** user (the two buttons must not take a whole row); the form by the agent.
- **Decision:** one button next to the date filter, on the calendar view only: it opens all months if all
  are closed, otherwise it closes them (replaces the two icons of D-044). The first item of the grid holds
  the search field and the filter chips, so that a new chip is seen. A list preview shows the frame about
  one second in, as the server does: with two cameras the very first frame can be black.

## D-053. Explore on-device transcription, English only (2026-12-23)
- **Decided by:** user.
- **Decision:** research transcription on the phone for English, accepting that other languages are not
  covered by it. Nothing in the app changes yet.

## D-054. The record screen waits for the record button (2026-12-23)
- **Decided by:** user; that the widget and the app shortcut still record at once is the agent's choice.
- **Decision:** opened from the app, the record screen shows the picture and records on a tap of the record
  button, so that the second camera and the place of the small window can be set up first. A setting "Start
  recording automatically", off by default, restores the start without a tap.

## Ideas, not decided: voice control
- Speech to text, then a language model that picks one command from a fixed list, then the app runs it through
  `domain`, as a button does. Start with search and filters; changes can be undone; deletion needs a confirmation on
  the screen. It is a plan feature and needs a network.

## D-055 Primary target: iPhone, United States (2026-12-23)

**Decided by:** the user.
**Decision:** The product target is an iPhone app for the United States market. The Android app is where the concept is
built and tested now, because the user has an Android phone; an Android version will exist too. The iPhone app must
offer at least the same functions as the Android app, possibly more.
**Reasoning:** The user expects the revenue to come from iPhone users in the United States.

## D-056 Build the processing variants into one app, switchable in Settings (2026-12-23)

**Decided by:** the user.
**Decision:** Implement the on-device variants, including those that depend on experimental APIs and libraries, and
let the user switch between them in Settings, to compare their behaviour in a single build. RAG search may be
implemented now.
**Alternative:** A separate measurement build for one variant first (the plan of the on-device transcription report).

## D-057 Scope of the processing variants and of RAG search (2026-12-23)

**Decided by:** the user.
**Decisions:**
- Implement every processing variant that is available, selectable in Settings: server pipeline, audio first,
  on-phone transcription after Stop and during recording, and calls from the phone directly to OpenAI. For the direct
  calls, find a way in which users use their own subscription or authorization instead of copying a key by hand.
- A branch may be deployed to the single server before the merge, including database changes. The only users are the
  user and their wife, who are testing.
- Existing transcripts of both may be indexed for search.
- Search returns the matching recordings and a generated answer to the question.
- The Vertex AI API is enabled to compare a Google embedding model with OpenAI.
- Most recordings are not in English. On-phone recognition is tried with the language code `ru-RU`, whatever the
  documentation says about support (this widens D-053, which covered English only).
- Audio may be sent over mobile data while the video waits for Wi-Fi.

## D-058 Server side of the processing variants and of search (2026-12-23)

**Decided by:** the agent, within D-056 and D-057.
**Decisions:**
- `POST /v1/videos/{id}/audio` (audio only, synchronous answer) and `POST /v1/videos/{id}/analysis` (transcript,
  optionally with tags, made on the phone). Steps done this way are not repeated by the worker.
- Search by meaning stores vectors as `real[]` in PostgreSQL and compares them in the server: exact search over one
  account. Alternative: pgvector (proposed by the research report), worth it when an account has many thousands of
  passages; it needs the extension in the test and CI databases.
- Recordings are indexed when a question is asked (only new or changed ones), which also covers existing transcripts.
- Both embedding models (OpenAI `text-embedding-3-small`, Google `gemini-embedding-001`) are selectable per question.
- The answer is written by `gpt-6-luna` from the 8 best passages; the order merges closeness of meaning and keywords.

## D-059: Newer build tools and an alpha camera library for recognition during recording (2026-12-23)
- Decision: Android Gradle Plugin 9.1.1 (built-in Kotlin), Gradle 9.3.1, compileSdk 37, KSP 2.3.16, CameraX
  1.8.0-alpha01. The sound reaches the recognizer through a `PassthroughAudioProcessor`, which leaves the recorded
  track unchanged, and a pipe (ML Kit `AudioSource.fromPfd` in streaming mode, or the system recognizer).
  targetSdk is unchanged.
- Reason: way D needs `Recorder.Builder.setAudioProcessors`, which exists from CameraX 1.8.0-alpha01, and that
  release requires compileSdk 37 and Android Gradle Plugin 9.1.0 or newer (its AAR metadata).
- Consequence: every recording in every way now uses the alpha camera library. Return to CameraX 1.7.0 if recording
  misbehaves on the phone; the upgrade is a separate commit.


## D-060: The record screen shows the whole frame, with black bars (2026-12-23)
- Decision: the preview shows the whole recorded 16:9 frame (`PreviewView.ScaleType.FIT_CENTER`); on a taller
  screen there are black bars above and below. The preview of a single camera is also set to 16:9.
- Reason: the preview filled the screen and cut about 10% of the frame width on each side of a Pixel 10a, so the
  small window of the second camera was elsewhere in the video than on the screen. The user wants to see
  everything that is recorded.
- Alternative: keep the full-screen preview and crop the video to the screen proportions.
- The user may change this later: they dislike both not seeing the whole frame and the black bars.

## D-061: Developer mode on the phone (2026-12-23)
- Decision: a switch in Settings shows a strip below every screen with the chosen way to make tags, the recognizer
  and language, the step that is running and the result or error of the last recording. The "processing" events of
  the app are also written to the server log (Cloud Logging).
- Reason: with a phone way that fails, the server makes the tags as before and nothing on the screen says so. The
  user should not have to send screenshots.

## D-062: Full technical telemetry (2026-12-23)
- Decision (the user): collect too much rather than miss something. The app logs its start with the phone model,
  every setting at the start and after each change, screens, actions during a recording, processing steps,
  recognizer checks, ChatGPT sign-in, questions (time and number of sources only) and crashes. All events are kept
  in the database and written to the server log.
- Kept from D-029: no diary content (no transcripts, tags, questions or answers).

## D-063: The town as the place, a tag for it, and a lighter player shade (2026-12-24)
- Decision (the user): the place name is the town where possible, not the province; every recording with a known
  place gets the town as a tag; the dark shade of the video player is lighter.
- Details (the agent): the geocoder's locality, else sub-admin area (district), else admin area (province). The tag
  is added once and can be removed; recordings made earlier are not changed. The shade is 25 % black instead of
  60 %; it is there so that the white buttons stay visible on a light picture.
- Rule for every platform: show and tag the town, never the province when something narrower is known. Order:
  town, district, province; the country is added to the shown place, the tag is the first part only. Android fields:
  `locality`, `subAdminArea`, `adminArea`. On iOS the corresponding `CLPlacemark` fields are `locality`,
  `subAdministrativeArea`, `administrativeArea` (to be checked on a device).
- Result (the user, 2026-12-25): the town (Alanya) is shown correctly on the Pixel 10a.

## D-064: Noise reduction with RNNoise, switchable (2026-12-24)
- Decision (the user): add a noise reduction library and compare recordings with and without it.
- Details (the agent): RNNoise 0.2 (BSD) with the model of its release, built with NDK 30.0.16248370 and CMake
  4.4.5, as a CameraX `AudioProcessor` before the encoder; the recorder records at 48 kHz, which RNNoise requires.
  "Reduce noise" in Settings, off by default. The speech recognizer of the phone gets the cleaned sound.
- Reason: the CameraX recorder has no setting for the audio source or for noise suppression.

## D-065: The mood button is only the face (2026-12-25)
- Decision (the user): no words about the mood on the video screen ("add mood", "suggested", "your choice"), only
  the mood icon, and the icon is tappable.
- Details (the agent): the button shows the face of the shown mood, or a neutral face outline icon when there is
  none; a tap slides out the faces as before (D-043). Which mood is shown is unchanged (D-027). Screen readers get
  "Choose mood".

## D-066: A tap on the small window swaps the two cameras (2026-12-25)
- Decision (the user): with two cameras, the inner and the outer camera can be swapped with a tap, also during a
  recording, into the same file.
- Details (the agent): the tap is on the small window; dragging it still moves it. The window keeps its place and
  size. Each time the camera opens, the back camera is the big one again. Android: only the CameraX composition
  settings (layer order, size, position) change; nothing is bound anew.

## D-067: Visual cues instead of instructions on the screens (2026-12-25)
- Decision (the user): screens are not filled with explanatory words; what an element is or does is shown by icons
  and shapes. On the video screen the "Your recording is saved ... delete it" block and the "Tags" heading are gone.
- Details (the agent): deleting is the trash icon in the top bar; the tag editor opens with the tag icon or a tap on
  a tag ("Edit tags" is gone). Icons keep spoken labels for screen readers. The top bar still says "Saved" right
  after a recording. Applies to every platform. The status lines about upload and transcripts are not changed yet.

## D-068: Small window, order of views, player controls, developer information (2026-12-25)
Decisions of the user; numbers chosen by the agent. All apply to every platform.
- The small window starts in the lower right corner of the picture, with the same distance to the right and bottom
  edges (4 % of the picture width). Dragged, it moves in steps of a grid (about 10 % of the picture width).
- A double tap on it swaps the cameras (changes D-066, which said a tap).
- Order of the views: Calendar, By tag, Tags. The app opens on the calendar, and Back returns to it.
- Player: no previous and next buttons; the playback buttons are at the bottom, not over the middle of the video;
  they disappear as soon as Play is pressed, and after 2 seconds when shown during playback.
- The developer information lies over the screen, half transparent, and reserves no space (changes D-061).
- Android: the controls are moved by overriding `exo_player_control_view.xml` of Media3 1.11.1.

## D-069: The model gives the reason for its mood (2026-12-25, requested by the user)
- With the mood the text model returns `mood_reason`: one or two sentences in the language of the transcript that name
  the words or statements on which the mood rests. The mood rests on the transcript only; face, voice and picture are
  not analysed.
- The app shows the reason under the tags in the developer mode only.
- It is kept for later analysis: column `videos.mood_reason`, and an entry in `processing_log` for every way of making
  tags (now also audio-first and phone recognition), while `KEEP_PROCESSING_LOG` is on. It is derived from diary
  content, so it is not written to Cloud Logging or to the telemetry, and it is deleted together with the video.
- Applies to every platform.

## D-070: The mood face is the first item of the row of tags (2026-12-25, requested by the user)
- The mood takes no row of its own. A tap on the face opens the faces to choose from under the row of tags; they close
  after a choice. Changes the layout of D-065. Applies to every platform.

## D-071: Delete local copies (2026-12-25, requested by the user)
The request is the function; the form below was chosen by the agent.
- One action in Settings, with the number and size of the files and a confirmation. No automatic removal.
- It removes the files of videos whose processing on the server is complete, after the server confirms its copy and
  the preview is cached. Notes, tags and transcripts stay; playback then needs a network.
- After that the server holds the only copy. Deleting the account also deletes these videos, and the dialog says so.
- Applies to every platform.
