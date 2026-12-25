#!/usr/bin/env python3
"""Builds docs/research/ios-on-device-research.pdf. Requires reportlab 4.x."""
import os

from reportlab.platypus import CondPageBreak, Spacer
from reportlab.lib.units import mm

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


def h1(text):
    return [CondPageBreak(45 * mm), P(text, H1)]


D = "https://developer.apple.com/documentation/"


def d(path, text):
    return a(D + path, text)


ANALYZER = d("speech/speechanalyzer", "SpeechAnalyzer")
TRANSCRIBER = d("speech/speechtranscriber", "SpeechTranscriber")
DICTATION = d("speech/dictationtranscriber", "DictationTranscriber")
W277 = a("https://developer.apple.com/videos/play/wwdc2025/277/", "WWDC25 session 277")
FEATURES = a("https://www.apple.com/ios/feature-availability/", "iOS feature availability")
AI_SUPPORT = a("https://support.apple.com/en-us/121115", "Apple Intelligence requirements")
MODELS = d("foundationmodels/detecting-available-apple-foundation-models", "model and device tables")

S = [Spacer(1, 16), P("iPhone: on-device processing for Video Diary", TITLE),
     P("Speech to text, camera audio, language models, embeddings, parity with Android, shared code", SUB),
     Spacer(1, 6),
     P("Research report, %s. Context: D-055 (iPhone in the United States is the primary target; the iPhone app offers "
       "at least the functions of the Android app). Sources are Apple and other vendors' official pages, linked in the "
       "text. No app code, server code or cloud setting was changed. Nothing was run on an iPhone." % DATE),
     P("<b>ND</b> = not documented: not found on the pages read. <b>Observed</b> = returned by the API on the "
       "development Mac (M1, macOS 27.3) with a read-only query. That is evidence about macOS, not documentation and "
       "not an iPhone measurement.")]

# ------------------------------------------------------------------ summary
S += h1("Summary")
S += bullets([
    "<b>English speech to text on the device is a released system API</b> (iOS 26): live during recording and for a "
    "finished recording, with volatile and final results and audio time ranges.",
    "<b>Audio of a running camera recording is available in a stable API</b> (AVCaptureAudioDataOutput). The same "
    "buffers can go to the file writer and to the recognizer. On Android the documented way is experimental and alpha.",
    "<b>Tags and mood can be produced without a server</b> on Apple Intelligence devices (iPhone 15 Pro and later, "
    "without iPhone 15 and 15 Plus) for English and Turkish. Ukrainian is not supported by Apple's model. iPhone 11 to "
    "14, 15, 15 Plus and SE run iOS 27 and do not get the model.",
    "<b>Ukrainian speech:</b> the newer transcriber does not list it on the Mac; the older dictation model does. "
    "Apple's own availability page lists Ukrainian dictation and does not list it under on-device dictation. Only a "
    "query on an iPhone settles this.",
    "<b>Simultaneous front and back recording into one file is supported</b> (AVCaptureMultiCamSession). Compositing "
    "the small window is our own code (GPU), which also gives live switching and dragging.",
    "<b>Every Android function has an iOS counterpart</b>, with two exceptions found: an app button that adds the "
    "widget, and the wallpaper colour theme (no API found for either).",
    "<b>Shared code:</b> recommended Kotlin Multiplatform for models, rules, database and sync; native SwiftUI, "
    "camera and AI on iOS (section 7).",
    "<b>Not documented and only measurable:</b> transcription speed and accuracy, tag quality, search quality, "
    "battery and heat."])

# ------------------------------------------------------------------ maturity
S += h1("1. Maturity and versions")
S += [table([["Capability", "API", "From", "State in the documentation"],
             ["Speech to text", "SpeechAnalyzer, SpeechTranscriber, DictationTranscriber", "iOS 26", "Released; no beta mark."],
             ["Helpers for file and capture input", "AssetInputSequenceProvider, CaptureInputSequenceProvider, AnalyzerInputConverter", "iOS 27", "Released (%s)." % d("updates/speech", "June 2026")],
             ["Camera audio buffers", "AVCaptureAudioDataOutput", "iOS 4", "Released."],
             ["Two cameras at once", "AVCaptureMultiCamSession", "iOS 13", "Released."],
             ["On-device language model", "Foundation Models", "iOS 26", "Released; the model changes with iOS updates."],
             ["Server model of Apple", "Private Cloud Compute", "iOS 27", "Released; managed entitlement."],
             ["Own models on the device", "Core AI / Core ML", "iOS 27 / iOS 11", "Released."],
             ["Contextual embeddings", "NLContextualEmbedding", "iOS 17", "Released."],
             ["Background job started by the user", "BGContinuedProcessingTask", "iOS 26", "Released."]],
            [38, 70, 18, 48]),
      P("iOS 27 and iOS 26 list the same oldest iPhones: iPhone 11 and SE (2nd generation) (%s, %s). Requiring iOS 27 "
        "excludes users who have not updated, and no hardware." % (
            a("https://support.apple.com/guide/iphone/iphone-models-compatible-with-ios-27-iphe3fa5df43/ios", "iOS 27"),
            a("https://support.apple.com/guide/iphone/iphone-models-compatible-with-ios-26-iphe3fa5df43/26/ios/26", "iOS 26")))]

# ------------------------------------------------------------------ speech
S += h1("2. Speech to text")
S += [table([["Item", "Documented"],
             ["Where it runs", "%s: the model 'operates entirely on-device', is downloaded as a system asset, updates itself and 'does not increase the app's size or memory usage'. The transcriber modules 'don't send audio data of the user's voice to Apple's servers' (%s)." % (W277, d("speech/asking-permission-to-use-speech-recognition", "permission article"))],
             ["Kind of speech", "Long-form and distant audio are named use cases (%s)." % W277],
             ["Model download", "%s: check, download with progress, reserve a locale. An app has a limited number of locales (observed: 5). Sizes: ND." % d("speech/assetinventory", "AssetInventory")],
             ["During recording", "Audio buffers go in as an asynchronous sequence (%s); volatile and final results come out. On iOS 27 %s creates an audio output to add to our capture session; on iOS 26 we convert the buffers to the format the analyzer reports." % (ANALYZER, d("speech/captureinputsequenceprovider/provider(from:in:compatiblewith:priority:)", "CaptureInputSequenceProvider"))],
             ["Finished recording", "iOS 27: %s reads a file or asset and converts it. iOS 26: analysis of an audio file; whether our video container is accepted directly: ND, so the audio track may have to be exported first." % d("speech/assetinputsequenceprovider", "AssetInputSequenceProvider")],
             ["Timestamps", "Time ranges per result are an option (%s). Search could jump to the moment, which Android does not have (D-009)." % d("speech/speechtranscriber/preset", "presets")],
             ["Names and special words", "%s takes context strings. A custom language model is documented for DictationTranscriber." % d("speech/analysiscontext", "AnalysisContext")],
             ["Punctuation", "DictationTranscriber presets state it. For SpeechTranscriber the preset table has no punctuation column: ND."],
             ["Limits", "Maximum duration: ND. Simultaneous analyses are limited by the device (error insufficientResources). Speed and accuracy: ND."],
             ["Background", "ND for SpeechAnalyzer. A job the user started can continue as %s, shown with progress." % d("backgroundtasks/performing-long-running-tasks-on-ios-and-ipados", "a continued background task")],
             ["Devices", "%s and %s. A list of supported iPhones: ND. DictationTranscriber is the documented fallback for older devices." % (d("speech/speechtranscriber/isavailable", "isAvailable"), d("speech/speechtranscriber/supportedlocales", "supportedLocales"))],
             ["Older API", "%s: recognition tasks are stopped after one minute and may use Apple's servers. Not a candidate." % d("speech/sfspeechrecognizer", "SFSpeechRecognizer")]],
            [34, 140])]
S += [CondPageBreak(60 * mm), P("Languages", H2),
      P("The developer documentation has no language list for the two transcribers; the app asks at run time."),
      table([["Source", "English", "Turkish", "Ukrainian"],
             ["SpeechTranscriber, observed on the Mac", "yes (en-US, GB, AU, CA, IE, IN, NZ, SG, ZA)", "no", "no"],
             ["DictationTranscriber, observed on the Mac", "yes (same list)", "yes (tr-TR)", "yes (uk-UA)"],
             ["%s: 'Dictation'" % FEATURES, "yes", "yes", "yes"],
             ["Same page: 'On-Device and Modeless Dictation'", "yes", "yes", "not listed"]],
            [62, 52, 26, 34]),
      P("DictationTranscriber 'does not support languages or locales that SFSpeechRecognizer only supports via "
        "network access' (%s). Which rows apply to an iPhone for Ukrainian is open (D-028 recorded the same Mac "
        "lists)." % DICTATION),
      P("Ukrainian without Apple's models", H2),
      P("The open-weight Whisper models list English, Turkish and Ukrainian (%s) and run on iPhone through the "
        "third-party open-source %s. The app ships or downloads the model. Ukrainian accuracy, speed, memory and "
        "battery on an iPhone: not measured." % (
            a("https://github.com/openai/whisper/blob/main/whisper/tokenizer.py", "language list"),
            a("https://github.com/argmaxinc/argmax-oss-swift", "WhisperKit")))]

# ------------------------------------------------------------------ audio
S += h1("3. Audio and video of a running recording")
S += bullets([
    "%s gives the audio sample buffers as they are recorded. %s writes video and audio buffers into one MP4 or "
    "QuickTime file. The app therefore owns the buffers and passes a copy to the recognizer." % (
        d("avfoundation/avcaptureaudiodataoutput", "AVCaptureAudioDataOutput"),
        d("avfoundation/avassetwriter", "AVAssetWriter")),
    "The simpler %s writes a file by itself. Pause and resume exist for it on iOS from iOS 18. It cannot record a "
    "composited picture, so it does not serve our picture-in-picture file." % d(
        "avfoundation/avcapturemoviefileoutput", "AVCaptureMovieFileOutput"),
    "The camera may not be used in the background (%s). Leaving the app ends the capture, so the app has to finish "
    "the file at that moment, as Android does. Phone calls and system pressure also interrupt the session (%s)." % (
        d("avfoundation/avcapturesession/interruptionreason/videodevicenotavailableinbackground", "interruption reason"),
        d("avfoundation/avcapturesession/interruptionreason", "all reasons"))])

S += [CondPageBreak(80 * mm), P("Front and back at once, one file, live switching, draggable window", H2),
      table([["Item", "Documented"],
             ["Support", "AVCaptureMultiCamSession.isMultiCamSupported is asked at run time. Apple's sample %s 'record[s] the output from the front and back cameras into a single movie file' and needs an A12 iPhone or later; all iPhones on iOS 26 and 27 are A13 or later." % d("avfoundation/avmulticampip-capturing-from-multiple-cameras", "AVMultiCamPiP")],
             ["Composition", "One output takes one camera; 'AVCapture outputs on iOS do not support media mixing'. The app composites two video outputs itself (Metal in Apple's sample) and writes the result (%s)." % a("https://developer.apple.com/videos/play/wwdc2019/249/", "WWDC19 session 249")],
             ["Switching and dragging", "Follows from own compositing: which picture is large and where the window is are parameters of each frame. The running file is not interrupted."],
             ["Turning a camera off", "A camera input can be disabled and enabled without interrupting the preview (%s), which saves power." % d("avfoundation/avcapturemulticamsession", "class reference")],
             ["Cost limits", "%s above 1.0 means the configuration cannot run. %s above 1.0 means it cannot run sustainably; the session stops at critical pressure. Only some camera formats are allowed, up to 1920x1440 at 30 fps unbinned." % (d("avfoundation/avcapturemulticamsession/hardwarecost", "hardwareCost"), d("avfoundation/avcapturemulticamsession/systempressurecost", "systemPressureCost"))],
             ["Pause", "With AVAssetWriter the app drops the buffers of the pause and shifts the timestamps (own code)."],
             ["Effort", "More own code than CameraX composition on Android: capture session, compositor, writer, orientation and mirroring."]],
            [34, 140])]

# ------------------------------------------------------------------ LLM
S += h1("4. Language models: tags and mood")
S += [P("Apple's on-device model", H2),
      table([["Item", "Documented"],
             ["Framework", "%s: text generation, typed output into Swift structures ('guided generation'), tool calls." % d("foundationmodels", "Foundation Models")],
             ["Tagging mode", "A %s returns topics, actions, objects and emotions as tags of one to a few lowercase words; the maximum count is set in the output type." % d("foundationmodels/categorizing-and-organizing-data-with-content-tags", "content tagging model")],
             ["Mood", "Guided generation can restrict the answer to our five values. Quality: ND."],
             ["Models (iOS 27)", "AFM 3 Core, 3 billion parameters: A17 Pro, A18, A18 Pro, A19. AFM 3 Core Advanced, 20 billion: A19 Pro, A20 Pro (%s)." % MODELS],
             ["iPhones", "15 Pro and 15 Pro Max, the 16 family, the 17 family, Air, 18 Pro and Pro Max, Duo (%s)." % AI_SUPPORT],
             ["Phone settings", "Device language and Siri language must be the same supported language. Up to 8 GB or 14 GB of storage for the system. On by default in iOS 27 (%s)." % AI_SUPPORT],
             ["Languages", "English and Turkish are listed; Ukrainian is not (%s). Observed: the model reports en-US and tr-TR supported, uk-UA not. A phone set to Ukrainian therefore does not meet the language requirement above, also for an English entry." % AI_SUPPORT],
             ["Context", "Input and output together: 4K tokens in iOS 27.0 and 27.1; 8K from 27.2 on A17 Pro to A19; 8K on Core Advanced (%s). A long recording has to be split." % MODELS],
             ["Guardrails", "Input and output are checked; sensitive source material can raise a guardrail error or a refusal, and typed output always uses the default guardrails (%s). Diary entries about violence or self-harm may get no tags." % d("foundationmodels/improving-the-safety-of-generative-model-output", "safety article")],
             ["Background", "Requests of an app in the background are rate limited (%s); the limit is ND." % d("foundationmodels/languagemodelsession/generationerror/ratelimited(_:)", "error reference")],
             ["Model changes", "Three model versions so far (iOS 26.0, 26.4, 27.0); Apple asks to re-test prompts after each (%s)." % d("foundationmodels/systemlanguagemodel", "SystemLanguageModel")],
             ["Terms", "%s forbid, among others, content that facilitates self-harm, use that enables dependency detrimental to mental health, and unsupervised high-risk medical decisions. Tagging a diary is not named. The wellbeing idea of D-027 needs a review against them." % a("https://developer.apple.com/apple-intelligence/acceptable-use-requirements-for-the-foundation-models-framework/", "Acceptable use requirements")]],
            [34, 140]),
      P("<b>Answer: can tags be produced without a server?</b> Yes, for English and Turkish on the devices above, "
        "offline and without a per-request fee. No for Ukrainian and for other iPhones. Tag quality compared with "
        "gpt-6-luna: not measured.")]

S += [CondPageBreak(70 * mm), P("For devices and languages the Apple model does not cover", H2),
      table([["Option", "What is documented", "Trade-off"],
             ["Server, as now", "Works for every device and for the languages of the current models.", "Audio and text leave the phone; fee per use."],
             ["%s (iOS 27)" % d("foundationmodels/adding-server-side-intelligence-with-private-cloud-compute", "Private Cloud Compute"), "32K context, daily limit per user. No API fee for members of the Small Business Program with under 2 million first-time downloads (%s)." % a("https://developer.apple.com/private-cloud-compute/", "eligibility"), "Needs a network and an Apple Intelligence device, so it does not add older iPhones or Ukrainian."],
             ["Open model in the app: %s with %s, or %s" % (a("https://ai.google.dev/gemma/docs/core", "Gemma 4 E2B"), a("https://ai.google.dev/edge/litert-lm/overview", "LiteRT-LM"), d("coreai", "Core AI")), "2.58 GB model file; Google reports for iPhone 17 Pro 56 tokens/s (GPU) and 25 (CPU). Trained on 140+ languages; Ukrainian is not named on the pages read. LiteRT-LM Swift API: 'Early Preview'.", "Large download; memory and speed on older iPhones ND; we own the quality."]],
            [42, 82, 50]),
      P("Without a language model, %s gives a sentiment score from -1 to 1 (observed: offered for English, not for "
        "Turkish or Ukrainian). It produces no tags." % d("naturallanguage/nltagscheme/sentimentscore", "NLTagger"))]

# ------------------------------------------------------------------ embeddings
S += h1("5. Text embeddings and search")
S += [table([["Option", "Documented", "English / Turkish / Ukrainian"],
             ["%s, sentence embedding" % d("naturallanguage/nlembedding", "NLEmbedding"), "Apple's suggestion for similarity of sentences. Language list and quality: ND.", "Observed: English, 512 values; none for Turkish and Ukrainian."],
             ["%s (iOS 17)" % d("naturallanguage/nlcontextualembedding", "NLContextualEmbedding"), "Transformer model, assets downloaded on request; text beyond the token limit is cut. Returns a vector per token; how to combine them for retrieval: ND.", "All three are %s (Ukrainian in a different model from English and Turkish, so their vectors are separate spaces). Observed: 512 values, 256 tokens." % d("naturallanguage/nlcontextualembedding/languages", "documented")],
             ["%s, semantic search" % d("corespotlight/csuserquery", "Core Spotlight"), "The app indexes its transcripts; queries also return items 'similar in meaning' (switch %s, iOS 18). The index stays on the device. Ranking and languages: ND." % d("corespotlight/csuserquerycontext/disablesemanticsearch", "disableSemanticSearch"), "ND"],
             ["%s / %s in the app" % (a("https://ai.google.dev/gemma/docs/embeddinggemma", "EmbeddingGemma"), "EmbeddingGemma 2"), "Open weights, 100+ languages, one vector space. First version: under 200 MB of RAM, 2K tokens. Version 2 text model: 165 MB, 8K tokens; Google reports 11.6 ms per text on iPhone 18 Pro GPU. Runs on Android too.", "100+ languages; the three are not named on the pages read."]],
            [44, 86, 44]),
      P("For RAG search (D-056) a model that runs on both platforms and on the server gives comparable vectors "
        "everywhere; Apple's vectors exist only on Apple devices. Long transcripts need splitting with every option. "
        "Retrieval quality of all options: not measured.")]

# ------------------------------------------------------------------ parity
S += h1("6. Android functions and the iOS way")
S += [P("From README.md, the status file and the decision log."),
      table([["Android function", "iOS way", "Note"],
             ["Record screen waits; setting for auto start (D-054)", "Own SwiftUI screen over a capture session", "Same."],
             ["Front/back switch and pause while recording (D-037)", "Multicam session or input change; own pause in the writer", "Section 3."],
             ["Both cameras in one file, live on/off, draggable window (D-051)", "AVCaptureMultiCamSession + Metal compositor + AVAssetWriter", "Supported; most own code."],
             ["Save on interruption", "Finish the writer on interruption or background notification", "%s keeps a partly written QuickTime file playable." % d("avfoundation/avassetwriter/moviefragmentinterval", "Fragment writing")],
             ["Orientation follows the phone", d("avfoundation/supporting-device-rotation-in-your-camera-app", "Device rotation support"), "Same."],
             ["Place of recording, about 1 km unless exact (D-036)", "Core Location; the user can grant %s; %s for town and country" % (d("corelocation/cllocationmanager/accuracyauthorization", "reduced accuracy"), d("mapkit/mkreversegeocodingrequest", "MapKit reverse geocoding")), "We keep our own rounding."],
             ["Cockpit instrument: compass, level meters, wave (D-042)", "Core Location heading; levels from the audio buffers; SwiftUI drawing", "Same data."],
             ["Home screen widget: one tap records (D-030)", "%s widget that %s of the app" % (d("widgetkit", "WidgetKit"), d("widgetkit/linking-to-specific-app-scenes-from-your-widget-or-live-activity", "opens the record screen")), "A widget does not record by itself. An in-app 'add widget' API: none found."],
             ["App shortcut records", d("appintents", "App Intents"), "Also Siri and Shortcuts."],
             ["Tag ball, calendar, folders by tag, tag and date filters, own tags", "SwiftUI; the grouping rules can be shared code", "Own drawing for the ball."],
             ["Playback, full screen, deletion", "AVKit", "Same."],
             ["Mood: 5 + 12 faces (D-043) and a suggestion", "SwiftUI; suggestion from section 4", "Same."],
             ["Looks: Classic and Cockpit (D-039)", "SwiftUI; same background pictures", "No API found for wallpaper colours."],
             ["Works without account or network (D-034)", "Local database; %s" % d("network/nwpathmonitor", "NWPathMonitor"), "Same."],
             ["Google sign-in (Identity Platform)", "%s with Google, plus %s" % (a("https://firebase.google.com/docs/auth/ios/google-signin", "Firebase Auth"), d("authenticationservices/implementing-user-authentication-with-sign-in-with-apple", "Sign in with Apple")), "Guideline 4.8 requires an equivalent privacy-preserving login next to Google."],
             ["Background upload, Wi-Fi only by default (D-023)", "%s; %s off" % (d("foundation/urlsessionconfiguration/background(withidentifier:)", "Background URLSession"), d("foundation/urlsessionconfiguration/allowsexpensivenetworkaccess", "expensive network access")), "See below."],
             ["Synchronisation between phones, deletions", "Same server API; background tasks or on app start", "Time of background runs is decided by iOS."],
             ["Transcripts, tags, search in transcripts", "Server as now, or on device (sections 2, 4, 5)", "Switchable in Settings (D-056)."],
             ["AI consent dialog (D-023)", "Own dialog", "Guideline 5.1.2(i): disclose sharing with third-party AI and get explicit permission."],
             ["Recording indicator", "Own blinking REC", "Guideline 2.5.14 requires consent and a clear indication."],
             ["Account deletion, technical log export", "Same server API; share sheet", "Guideline 5.1.1(v) requires in-app deletion."],
             ["Plans (D-033), later subscriptions (D-014)", "%s; server maps purchases to the account" % d("storekit/in-app-purchase", "StoreKit In-App Purchase"), "Server work, not on iOS only."]],
            [56, 68, 50]),
      P("App Review guideline numbers refer to the %s." % a("https://developer.apple.com/app-store/review/guidelines/", "App Review Guidelines"))]

S += [CondPageBreak(60 * mm), P("Background upload", H2)]
S += bullets([
    "The system performs the transfer in a separate process; it continues when the app is suspended or terminated by "
    "the system. If the user closes the app in the app switcher, the transfers are cancelled. Only uploads from a file "
    "are supported, and transfers started in the background are scheduled at the system's discretion (%s)." % d(
        "foundation/downloading-files-in-the-background", "background sessions"),
    "URLSession's automatic resumption works with the IETF resumable upload draft (%s). Our upload uses the Cloud "
    "Storage protocol (%s), so the app has to do the resumption: send the whole file in one request; after a failure "
    "ask for the stored offset and upload the rest from a temporary file." % (
        d("foundation/pausing-and-resuming-uploads", "resumable uploads"),
        a("https://cloud.google.com/storage/docs/performing-resumable-uploads", "Google page")),
    "The Android app sends 8 MiB chunks. On iOS one large task is preferable: each restart of the app in the "
    "background to send a next chunk is delayed increasingly by the system."])

S += [CondPageBreak(70 * mm), P("What iOS could offer beyond Android", H2),
      table([["Possibility", "API", "Note"],
             ["Record button in Control Center, on the Lock Screen, on the Action button", d("widgetkit/creating-controls-to-perform-actions-across-the-system", "Controls (iOS 18)"), "Opens the app."],
             ["Record from the locked phone", d("lockedcameracapture", "LockedCameraCapture (iOS 18)"), "Separate extension with its own restrictions."],
             ["Start and stop with hardware buttons", d("avkit/avcaptureeventinteraction", "AVCaptureEventInteraction (iOS 17.2)"), "While the camera screen is open."],
             ["Jump from a search result to the moment", "Transcriber time ranges", "Needs on-device transcripts."],
             ["Offline transcripts, tags and mood without a fee", "Sections 2 and 4", "Device and language limits."],
             ["Mood in the Health app", d("healthkit/hkstateofmind", "HealthKit State of Mind (iOS 18)"), "Health data rules (guideline 5.1.3)."],
             ["Prompts for an entry from the day's events", d("journalingsuggestions", "Journaling Suggestions"), "Entitlement required."],
             ["Upload or processing progress on the Lock Screen", d("activitykit", "Live Activities"), ""],
             ["Entries findable in system search", d("corespotlight", "Core Spotlight"), "Diary content in system search is a privacy choice."]],
            [68, 60, 46])]

# ------------------------------------------------------------------ sharing
S += h1("7. Sharing code with the Android app")
S += [P("Current Android code, lines of Kotlin in main sources: domain 263, data 1,622, capture 455, design 857, ui "
        "3,589, app 209. The layers of D-032 are already separate modules."),
      table([["Option", "Shared", "For", "Against"],
             ["A. Native Swift app", "Server API only", "Direct use of every Apple API; no new build tooling.", "Rules, database, sync written twice and kept equal by hand."],
             ["B. Kotlin Multiplatform for domain and data; SwiftUI, camera and AI native", "Models, rules, database, sync, API client", "Core technology stable for Android and iOS (%s); supported by Google for business logic; Room works on KMP (%s)." % (a("https://kotlinlang.org/docs/multiplatform/supported-platforms.html", "stability"), a("https://developer.android.com/kotlin/multiplatform", "Android page")), "OkHttp and Android-only parts of data have to be replaced. Kotlin cannot import pure Swift modules (%s), so Speech and Foundation Models are Swift code behind shared interfaces. %s is Beta." % (a("https://kotlinlang.org/docs/native-objc-interop.html", "interop"), a("https://kotlinlang.org/docs/native-swift-export.html", "Swift export"))],
             ["C. B plus Compose Multiplatform UI", "B and most screens and themes", "Compose on iOS is Stable (%s); Cockpit and tag ball written once." % a("https://kotlinlang.org/docs/multiplatform/supported-platforms.html", "stability"), "Camera, widget, controls and Live Activities stay Swift; screens do not automatically follow new iOS look and behaviour."],
             ["D. Rewrite both in Flutter", "Almost all UI and logic in Dart", "One UI code base (%s)." % a("https://docs.flutter.dev/reference/supported-platforms", "platforms"), "Discards the Android code; camera composition, AI, widget and background work still native on both."],
             ["E. Swift core used by Android", "Logic written in Swift", "Official %s (first in Swift 6.3)." % a("https://www.swift.org/documentation/articles/swift-sdk-for-android-getting-started.html", "Swift SDK for Android"), "Android data layer rewritten and bridged to Kotlin; youngest option."]],
            [40, 30, 47, 57]),
      P("<b>Recommendation: B.</b> It shares the part where two implementations would drift apart (synchronisation, "
        "tag merging, grouping) and leaves the iPhone interface and device APIs native, in line with D-055. Own "
        "judgement, not measured: the move of the data module to common code is the main cost.")]

# ------------------------------------------------------------------ next
S += h1("8. What has to be measured, and what it needs")
S += [P("Nothing below can be answered from documentation. It needs a physical iPhone (the simulator has no camera), "
        "Xcode (not installed on the development Mac) and, for TestFlight and App Store "
        "distribution, an Apple developer account. An Apple Intelligence iPhone is needed for section 4."),
      table([["Question", "Measurement"],
             ["Ukrainian and Turkish speech on iPhone", "Query supportedLocales of both transcribers; then word error rate on fixed texts."],
             ["English speed and accuracy", "Time from stop to final text; word error rate against gpt-transcribe."],
             ["Tags and mood", "Same transcripts through the Apple model and gpt-6-luna, judged side by side; count guardrail errors."],
             ["Search", "The retrieval test of the RAG report with each embedding option."],
             ["Two-camera recording with live transcription", "hardwareCost, systemPressureCost, heat and battery over 5 and 15 minutes."]],
            [62, 112])]

S += h1("9. Decisions for you")
S += [table([["#", "Decision", "Recommendation"],
             ["1", "Minimum iOS version: 26 or 27", "27: simpler speech input, no older hardware lost, one model API generation."],
             ["2", "iPhones without Apple Intelligence: server tags, a downloaded open model, or no automatic tags", "Server, as now; revisit after measuring."],
             ["3", "Must Ukrainian work on the device?", "No for the US launch: server path for it."],
             ["4", "Code sharing: option A to E", "B."],
             ["5", "Use Private Cloud Compute", "Not in the first version: it adds no devices or languages."],
             ["6", "Embeddings: Apple's, EmbeddingGemma, or server only", "Compare EmbeddingGemma and Apple's in the retrieval test."],
             ["7", "Which iPhone to test on, and when to open the Apple developer account", "An iPhone 15 Pro or later."]],
            [8, 100, 66])]

build(os.path.join(HERE, "ios-on-device-research.pdf"), "Video Diary - on-device processing on iPhone",
      "Video Diary - on-device processing on iPhone (%s)" % DATE, S)
print("done")
