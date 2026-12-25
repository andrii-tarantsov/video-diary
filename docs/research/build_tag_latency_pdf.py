#!/usr/bin/env python3
"""Builds docs/research/tag-latency-research.pdf. Requires reportlab 4.x."""
import os

from reportlab.platypus import Spacer

from pdfkit import H1, H2, P, SUB, TITLE, build, bullets
from pdfkit import table as plain_table

HERE = os.path.dirname(os.path.abspath(__file__))
DATE = "2026-12-23"


def table(rows, widths):
    t = plain_table(rows, widths)
    t.spaceAfter = 6
    return t


def a(url, text):
    return '<a href="%s" color="#1a4fb4">%s</a>' % (url, text)


AD = "https://developer.android.com"
ML = "https://developers.google.com/ml-kit/genai"
OA = "https://developers.openai.com/api"
CL = "https://platform.claude.com/docs/en"
RUN = "https://docs.cloud.google.com/run/docs"

S = [Spacer(1, 20), P("Tags right after recording", TITLE),
     P("Where the time goes today and how to shorten it", SUB), Spacer(1, 6),
     P("Research report, %s. No app, server or cloud setting was changed. Claims come from our own logs (section 1) "
       "or from the linked official documentation. 'Not documented' means not found on the pages read; "
       "'not measured' means no number exists." % DATE)]

# ------------------------------------------------------------------ summary
S += [P("Summary", H1)]
S += bullets([
    "Today, from the moment the app registers a new recording until the phone fetches the tags: <b>median 37 s, "
    "90th percentile 74 s</b> (33 recordings).",
    "The three large parts: waiting for the phone's next check (median 16 s), cold start of the worker "
    "(about 12 s, in 18 of 33 cases), video upload (median 9 s). Transcription plus tagging takes a median of 3 s. "
    "Queue and FFmpeg audio extraction take about 1 s together.",
    "<b>Recommendation:</b> send only the audio track to the API right after the stop and return the tags in the "
    "same response; wake the API when recording starts. Estimated: median 3 to 4 s, 90th percentile about 6 s. "
    "Same providers, models and data as today.",
    "If that is still too slow: transcribe while recording with OpenAI realtime transcription (about 1 to 2 s "
    "after stop, not measured; transcription costs 3.8 times more).",
    "On-device transcription and tagging are not recommended for now: no page read documents Ukrainian for them, "
    "and Pixel 10a is not on the Gemini Nano device list."])

# ------------------------------------------------------------------ measurements
S += [P("1. Measured today", H1),
      P("Sources, all read-only: Cloud Run request and system logs, and creation times of the stored objects "
        "(metadata only; no video, audio or transcript was opened). Period 2026-12-22 to 2026-12-23. "
        "Excluded: two recordings whose upload finished 14 and 28 minutes after registration, one run that "
        "ended with a server error, one with incomplete data."),
      table([["Stage", "Median", "90th pct.", "Maximum"],
             ["Registration of the recording to video stored (includes upload)", "8.7 s", "22.5 s", "66.9 s"],
             ["'Upload complete' request", "0.3 s", "1.5 s", "2.0 s"],
             ["Cloud Tasks queue", "0.0 s", "0.1 s", "0.1 s"],
             ["Worker request start to thumbnail stored, cold instance (18 cases)", "12.8 s", "14.9 s", "15.4 s"],
             ["The same, warm instance (15 cases)", "0.6 s", "1.3 s", "5.4 s"],
             ["FFmpeg audio extraction", "1 s", "2 s", "2 s"],
             ["Audio download, gpt-transcribe, gpt-6-luna, database", "2.8 s", "5.3 s", "6.0 s"],
             ["Server finished to the phone fetching the video", "16.4 s", "30.2 s", "327 s"],
             ["<b>Registration to tags on the phone (sum per recording)</b>", "<b>37 s</b>", "<b>74 s</b>", "342 s"]],
            [105, 22, 22, 25]),
      P("Recordings: median length 17.5 s (1.6 to 83 s), median file 25 MB (about 11 Mbit/s). Upload took a median "
        "of 0.5 s per second of video, at a median of 2.8 MB/s. Object times are accurate to about 1 s. "
        "Medians of the stages do not add up to the median of the total."),
      P("Not measured: the time from the stop button to the registration request on the phone; the split between "
        "transcription and tagging (the processing log in the database records it and the admin page shows it; it "
        "was not read here because it is stored together with diary content); the time to draw the tags."),
      P("Why each part is slow", H2)]
S += bullets([
    "<b>Phone check:</b> after the upload the app schedules the next check with WorkManager 20 s later "
    "(<font face='Courier'>FOLLOW_UP_SECONDS</font> in SyncController). Nothing tells the phone that the server is done.",
    "<b>Cold start:</b> both services scale to zero. One start read in detail: 3.3 s until the server code begins to "
    "connect to the database, 2.0 s for the connection, about 1.7 s for migration check and Ktor start, then about "
    "5.6 s until the first thumbnail was stored. Startup CPU boost is not enabled.",
    "<b>Upload:</b> the whole video is sent before anything starts, although transcription needs only the audio.",
    "<b>Wi-Fi only</b> (the default, D-023): on mobile data the upload, and so the tags, wait for Wi-Fi."])

# ------------------------------------------------------------------ option 1
S += [P("2. Option 1: transcribe on the phone, send only text", H1),
      P("Platform APIs", H2),
      table([["API", "Documented facts", "Ukrainian / mixed speech"],
             ["%s (on-device recognizer)" % a(AD + "/reference/android/speech/SpeechRecognizer", "Android SpeechRecognizer"),
              "On-device factory from API 31, marked deprecated in favour of the 'prefer offline' extra, which may have "
              "no effect. The languages of a phone can be queried from API 33. File or pipe input "
              "(16-bit PCM) and segmented sessions from API 33; a recognizer may not support them "
              "(%s)." % a(AD + "/reference/android/speech/RecognizerIntent", "RecognizerIntent"),
              "No language list in the documentation. Language detection and switching from API 34, 'may have no effect'."],
             [a(ML + "/speech-recognition/android", "ML Kit GenAI Speech Recognition") + " (beta, no SLA)",
              "Reads files. Basic mode: API 31+. Advanced (Gemini Nano): Pixel 10 and 11 series and some chipsets; "
              "Pixel 10a is not named.",
              "Ukrainian is in neither published list (the page says more locales exist, without naming them). "
              "English (en-US) is listed, Turkish as beta."]],
            [36, 80, 58]),
      P("Whisper on the phone (%s)" % a("https://github.com/ggml-org/whisper.cpp", "whisper.cpp"), H2),
      P("Model files 75 MiB (tiny), 142 MiB (base), 466 MiB (small), needing about 270, 390 and 850 MB of memory. "
        "The %s recommends tiny or base on Android. Speed on Android phones is not published. The %s reports lower "
        "accuracy for low-resource languages; accuracy for Ukrainian and for mixed speech is not documented there." % (
            a("https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android", "Android example"),
            a("https://huggingface.co/openai/whisper-large-v3-turbo", "model card of large-v3-turbo"))),
      P("Assessment", H2),
      table([["Criterion", "Finding"],
             ["Latency", "Removes upload and FFmpeg. Recognition time on Pixel 10a: not measured, not published. "
                         "The tag call on the server is still needed (at most the 2.8 s measured for both AI steps)."],
             ["Cost", "No transcription fee (today $0.0045 per audio minute)."],
             ["Device support", "minSdk of the app is 26; the useful functions need API 31 to 34, so the server path must stay as a fallback. "
                                "Pixel 10a (%s: Tensor G4, 8 GB RAM) has a new enough Android for the platform API; which languages its "
                                "recognizer offers has to be queried on the device." % a("https://support.google.com/pixelphone/answer/7158570", "specification")],
             ["Microphone", "%s: two ordinary apps cannot capture at the same time. Live recognition by the system service during a "
                            "recording is therefore at risk of silence. Recognizing the finished file, or feeding our own audio, avoids this."
                            % a(AD + "/media/platform/sharing-audio-input", "Android rule")],
             ["Privacy, offline", "With an on-device model the audio stays on the phone and transcription works offline. The general "
                                  "SpeechRecognizer 'is likely to stream audio to remote servers'. Tagging still needs a network."],
             ["Effort", "Large: a second transcription path, model download, language handling, fallback, and a server endpoint that accepts text."]],
            [32, 142]),
      P("One measurement would settle the open point without guessing: log "
        "<font face='Courier'>checkRecognitionSupport</font> for uk-UA and tr-TR on the Pixel 10a.")]

# ------------------------------------------------------------------ option 2
S += [P("3. Option 2: call OpenAI or Anthropic directly from the phone", H1),
      P("Keys", H2),
      P("A provider key must not be in the APK. OpenAI: %s. The repository and the APK releases are public." %
        a("https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety",
          "'Never deploy your key in client-side environments like browsers or mobile apps'")),
      table([["Short-lived credential", "What it is for", "Usable for tags from an Android phone?"],
             [a(OA + "/reference/resources/realtime/subresources/client_secrets/methods/create", "OpenAI Realtime client secret"),
              "Issued by our server. Lifetime 10 s to 2 h, default 10 min.",
              "Documented for realtime sessions (%s). Use with the Responses API, which the tag step calls, is not documented." %
              a(OA + "/docs/guides/realtime-transcription", "transcription included")],
             [a(OA + "/docs/guides/workload-identity-federation", "OpenAI workload identity federation"),
              "Servers, CI, clusters.", "End users of a mobile app are not a documented use."],
             [a(CL + "/manage-claude/workload-identity-federation", "Anthropic workload identity federation"),
              "CI, servers, clusters.", "No: for workloads with an identity provider."],
             [a(CL + "/manage-claude/authentication", "Anthropic App Attest"),
              "iOS and macOS apps call Claude without a key in the app.",
              "No Android counterpart is listed. Relevant for the later iPhone app (D-013)."]],
            [46, 50, 78]),
      P("Anthropic has no role in transcription here: its current models take %s. Claude Haiku 5.5 could produce tags "
        "($0.10 / $0.50 per million input / output tokens up to 100,000 tokens of prompt, the same as gpt-6-luna). Its %s does not include "
        "Ukrainian or Turkish." % (
            a(CL + "/models/haiku-5-5/overview", "text and images as input"),
            a(CL + "/build-with-claude/multilingual-support", "published language scores"))),
      P("Assessment", H2),
      table([["Criterion", "Finding"],
             ["Latency", "A direct tag call removes one hop through our server and its cold start. It needs a transcript first, so it "
                         "does not help by itself. Not measured."],
             ["Cost, quality", "Same as through the server for the same model."],
             ["Privacy and control", "Text goes to the same provider. Consent, plan check (D-033), prompt and usage limits move into the "
                                     "app, where a modified client can skip them."],
             ["Offline", "Does not work."],
             ["Verdict", "Not recommended for tags. The one short-lived credential OpenAI offers to a client is for realtime sessions (section 4.2)."]],
            [32, 142]),
      P("Related: Google's %s calls Gemini from an Android app without a key of our own, protected by %s; Gemini takes "
        "audio and lists Ukrainian and Turkish among its %s. It would change the provider chosen in D-003; speed and tag "
        "quality were not measured." % (
            a("https://firebase.google.com/docs/ai-logic", "Firebase AI Logic"),
            a("https://firebase.google.com/docs/ai-logic/app-check", "App Check"),
            a("https://firebase.google.com/docs/ai-logic/models", "model languages")))]

# ------------------------------------------------------------------ option 3
S += [P("4. Option 3: other ways", H1),
      P("4.1 Audio first, synchronous answer (recommended)", H2),
      P("After the stop the app copies the audio track out of the MP4 without re-encoding (%s, %s), sends it to a new "
        "API endpoint, and the response carries transcript state, tags and mood. The video upload continues in the "
        "background as today. The worker already skips steps that are marked done." % (
            a(AD + "/reference/android/media/MediaExtractor", "MediaExtractor"),
            a(AD + "/reference/android/media/MediaMuxer", "MediaMuxer"))),
      table([["Part", "Estimate", "Basis"],
             ["Copy the audio track on the phone", "not measured", "no re-encoding"],
             ["Send it", "below 1 s", "17.5 s of audio at an assumed 128 kbit/s is 0.3 MB; measured upload speed 2.8 MB/s"],
             ["Transcription and tags", "median about 3 s, 90th pct. about 5 s", "measured today, including a storage download"],
             ["API cold start, if not hidden", "about 12 s or more", "worker measurement; one API sample took 16 s"],
             ["<b>Total with a warm API</b>", "<b>3 to 4 s median, about 6 s 90th pct.</b>", "sum, without the unmeasured copy"]],
            [52, 50, 72]),
      P("<b>Cold start without minimum instances:</b> the app sends a small request when recording starts. Cloud Run "
        "'might keep instances idle' for %s. A recording longer than the start-up time hides the cold start; a shorter "
        "one hides part of it. The services use instance-based billing, so idle time is billed: $0.000018 per "
        "vCPU-second and $0.000002 per GiB-second (%s), at most about $0.02 for 15 idle minutes of the API "
        "(1 vCPU, 1 GiB), before the free tier." % (
            a(RUN + "/about-instance-autoscaling", "up to 15 minutes"),
            a("https://cloud.google.com/run/pricing", "pricing"))),
      P("Changes: a server endpoint and tests; the OpenAI secret made readable by the API service (Terraform); in the "
        "app audio extraction, the new request, the wake-up request and showing the answer. Effort: medium. Audio stays "
        "below the 25 MB %s for about 26 minutes at 128 kbit/s; longer recordings take the present path. The bit rate "
        "of our recordings' audio was not measured (the app does not set it)." %
        a(OA + "/docs/guides/speech-to-text", "file limit")),
      P("Offline: the request waits in WorkManager and tags appear when the network returns. Privacy: the same audio goes "
        "to the same provider as today. Device support: all supported phones."),
      P("4.2 Transcription while recording", H2),
      P("The server issues a client secret; the phone streams PCM audio (the guide's example: 24 kHz mono) to %s; at stop "
        "the transcript is nearly complete and one tag call remains." % a(OA + "/docs/guides/realtime-transcription", "gpt-live-transcribe")),
      table([["Criterion", "Finding"],
             ["Latency", "About 1 to 2 s after stop; an estimate, not measured. OpenAI publishes no latency figures."],
             ["Cost", "%s against $0.0045 per minute for %s. At 30 minutes per user and month: $0.51 against $0.14." % (
                 a(OA + "/docs/models/gpt-live-transcribe", "$0.017"), a(OA + "/docs/models/gpt-transcribe", "gpt-transcribe"))],
             ["Quality", "No published comparison. Takes language hints; returns no detected language."],
             ["Privacy", "%s: abuse-monitoring logs of the Realtime API are kept 30 days; of the file transcription endpoint, none." %
                         a(OA + "/docs/guides/your-data", "OpenAI data table")],
             ["Phone as client", "The transcription guide describes the client secret for a browser client. For browser and mobile clients "
                                 "the %s recommends WebRTC. Transcription from an Android app with a client secret is not described as such; "
                                 "confirm this before building." % a(OA + "/docs/guides/realtime-websocket", "WebSocket guide")],
             ["Offline", "No live transcript; the path of 4.1 remains as fallback."],
             ["Audio source", "CameraX gives the samples of a running recording through %s, added in 1.8.0-alpha01 and experimental; "
                              "the app uses 1.7.0. A second recorder inside the app was not researched." %
                              a(AD + "/reference/androidx/camera/video/AudioProcessor", "AudioProcessor")],
             ["Effort", "Large: streaming client, turn commits (the model has no server voice detection), pause and camera switching, reconnects."]],
            [32, 142]),
      P("4.3 On-device model for tags", H2),
      table([["Candidate", "Documented facts"],
             ["Gemini Nano (%s)" % a(ML + "/prompt/android", "ML Kit Prompt API"),
              "Pixel 10a is not on the %s (Pixel 9, 10 and 11 models are). No list of validated languages. Calls may be blocked "
              "when the app is not in the foreground. Structured output is experimental." % a(ML, "device list")],
             ["Gemma through %s" % a("https://developers.google.com/edge/litert-lm/overview", "LiteRT-LM"),
              "Download from about 1 GB (Gemma3-1B) to 3.6 GB. Speed is published for other phones (S24 and S26 Ultra), not for "
              "Pixel 10a. Ukrainian quality is not documented on the pages read."]],
            [46, 128]),
      P("Works offline and keeps the text on the phone, but needs an on-device transcript (section 2). Effort: large."),
      P("4.4 Smaller measures", H2),
      table([["Measure", "Effect", "Effort"],
             ["Check the server every 2 to 3 s while the app is open, instead of 20 s", "Saves most of the 16 s median. Unnecessary for new recordings with 4.1.", "Small"],
             ["%s message when tags are ready" % a("https://firebase.google.com/docs/cloud-messaging/android/message-priority", "Push (FCM)"),
              "For results that arrive while the app is closed.", "Medium"],
             [a(RUN + "/configuring/services/cpu", "Startup CPU boost"), "Google: up to 50% shorter Java start-up. Billed for the boosted time. Gain here not measured.", "Small (setting)"],
             [a(RUN + "/tips/java", "AppCDS archive in the image"), "Shorter JVM start; gain not measured.", "Small to medium"],
             ["Send language hints (<font face='Courier'>languages</font>) to gpt-transcribe", "OpenAI: hints help with multilingual audio and code-switching. A quality measure.", "Small"],
             ["Thumbnail and audio in parallel", "At most about 1 s. No gain for tags with 4.1.", "Small"],
             ["Minimum instances", "Removes cold starts; about $53 per month for the API size, $105 for the worker size. Not changed; your decision.", "Setting"],
             ["Uploading the video while it is still being recorded", "Not researched; unnecessary for tags with 4.1.", "-"]],
            [66, 80, 28])]

# ------------------------------------------------------------------ comparison
S += [P("5. Comparison", H1),
      table([["", "Today", "4.1 Audio first", "4.2 Live", "Fully on device"],
             ["Tags after stop", "37 s median (measured from registration)", "3 to 4 s (estimate)", "1 to 2 s (estimate)", "not measured"],
             ["Transcription per audio minute", "$0.0045", "$0.0045", "$0.017", "none"],
             ["Ukrainian, mixed speech", "gpt-transcribe: language hints; no published list naming Ukrainian", "as today",
              "gpt-live-transcribe: hints; not documented by language", "not documented"],
             ["Pixel 10a", "works", "works", "works (CameraX alpha needed)", "not on the Gemini Nano list"],
             ["Offline", "later, when online", "later, when online", "falls back to 4.1", "immediate, if models exist"],
             ["Data leaves phone", "video, audio, text", "the same", "the same; longer retention", "text; video for sync"],
             ["Effort", "-", "medium", "large", "large"]],
            [32, 37, 33, 38, 34]),
      P("Tag text costs are negligible next to transcription: a short transcript and answer of a few hundred tokens at "
        "$0.10 / $0.50 per million tokens is well below $0.001 (%s). Quality of transcripts and tags on real "
        "recordings has not been tested systematically for any option (open decision 7)." % a(OA + "/docs/pricing", "OpenAI pricing"))]

# ------------------------------------------------------------------ recommendation
S += [P("6. Recommendation", H1)]
S += bullets([
    "<b>Step 1:</b> audio first with a synchronous answer (4.1), the wake-up request at recording start, and language "
    "hints. It removes the upload, the queue, FFmpeg and the 20 s wait from the tag path.",
    "<b>Then measure</b> stop-to-tags on the Pixel 10a with technical log events (no diary content).",
    "<b>Step 2, only if 3 to 4 s is too slow:</b> live transcription (4.2).",
    "<b>Later, for offline use:</b> query the Pixel 10a for on-device uk-UA support before any on-device work."])
S += [P("Decisions needed before step 1", H2)]
S += bullets([
    "May the audio track (well under 1 MB for a typical recording) be sent over mobile data while 'Wi-Fi only' is on? "
    "The video would still wait for Wi-Fi.",
    "May the API service read the OpenAI key (today only the worker can)?"])

build(os.path.join(HERE, "tag-latency-research.pdf"), "Video Diary - tag latency",
      "Video Diary - tag latency research (%s)" % DATE, S)
print("done")
