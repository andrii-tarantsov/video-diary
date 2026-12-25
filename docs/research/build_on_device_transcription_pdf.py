#!/usr/bin/env python3
"""Builds docs/research/on-device-transcription.pdf. Requires reportlab 4.x."""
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
MLP = "https://developers.google.com/ml-kit/genai/speech-recognition/android"
ML = a(MLP, "ML Kit page")
SR = a(AD + "/reference/android/speech/SpeechRecognizer", "SpeechRecognizer")
RI = a(AD + "/reference/android/speech/RecognizerIntent", "RecognizerIntent")
AP = a(AD + "/reference/androidx/camera/video/AudioProcessor", "AudioProcessor")
SHARE = a(AD + "/media/platform/sharing-audio-input", "audio sharing rules")

S = [Spacer(1, 20), P("On-device transcription, English", TITLE),
     P("Pixel 10a: what the documentation covers, and a measurement build", SUB), Spacer(1, 6),
     P("Research report, %s. Follows decision D-053: English only, the limitation is accepted. No app or server "
       "change was made. 'Not documented' means not found on the pages read. Nothing was run on a phone." % DATE)]

S += [P("Summary", H1)]
S += bullets([
    "<b>Finished recording:</b> a documented route exists with ML Kit GenAI Speech Recognition: copy the AAC track "
    "from the MP4 into an M4A file (no re-encoding) and give that file to the recognizer. ML Kit lists M4A as an "
    "input format and does not list MP4.",
    "<b>During the recording:</b> the one documented way to get the audio of a running CameraX recording is "
    "AudioProcessor, which is experimental and in an alpha release (1.8.0-alpha01; the app uses 1.7.0).",
    "<b>Plan:</b> measure the finished-file route on the phone first. It needs no server change.",
    "Not documented and only measurable: speed, accuracy, maximum length, punctuation, and which of the two ML Kit "
    "modes the Pixel 10a offers."])

# ------------------------------------------------------------------ ML Kit
S += [P("1. ML Kit GenAI Speech Recognition", H1),
      P("Source for this section: %s and its %s." % (
          ML, a("https://developers.google.com/android/reference/com/google/mlkit/genai/speechrecognition/SpeechRecognizer",
                "class reference"))),
      table([["Item", "Documented"],
             ["Status", "Beta: 'not subject to any SLA or deprecation policy'."],
             ["Library", "com.google.mlkit:genai-speech-recognition:1.0.0-beta1; minSdk 26, Kotlin 2.0 (the app fits both)."],
             ["Basic mode", "'the traditional on-device speech recognition model'; devices with API level 31 and higher; en-US listed."],
             ["Advanced mode", "Generative model; 'Pixel 10 and Pixel 11 series' and some chipsets; en-US listed. Pixel 10a is not named. "
                               "checkStatus() answers on the device."],
             ["Model download", "checkStatus(), then download(), which reports progress. Sizes: not documented."],
             ["File input", "AudioSource.fromFile or fromUri. 'MP3, WAV, FLAC, M4A, and OGG files are decoded automatically on the device.'"],
             ["Raw input", "AudioSource.fromPfd: headerless 16-bit PCM, 16 kHz, mono. Streaming mode expects real-time pace, about 32,000 bytes per second."],
             ["Speed", "For a finished input: 'transcribes it faster than real time'. No figure."],
             ["Results", "Partial and final text per segment, then a completed response. No word timing for files."],
             ["Length limit", "Not documented."],
             ["Punctuation", "Not documented."],
             ["Errors", "Delivered as ErrorResponse; no list of codes."],
             ["Foreground", "Not stated for speech. The overview says other GenAI APIs are meant for use in the foreground."],
             ["Other limits", "Not supported with an unlocked bootloader. The %s asks for an up-to-date 'Speech Services by Google' on Android 11+." %
                              a("https://github.com/googlesamples/mlkit/tree/master/android/speech", "official sample")]],
            [34, 140])]

S += [P("The finished-file route", H2)]
S += bullets([
    "%s reads the AAC samples of the MP4; %s writes them unchanged into an MPEG-4 file with one audio track. Android "
    "lists %s as extractor and muxer containers for AAC LC, and MediaMuxer documents a single audio track." % (
        a(AD + "/reference/android/media/MediaExtractor", "MediaExtractor"),
        a(AD + "/reference/android/media/MediaMuxer", "MediaMuxer"),
        a(AD + "/media/platform/supported-formats", ".mp4 and .m4a")),
    "The M4A file goes to AudioSource.fromFile. Decoding and any conversion are done by the library.",
    "Not documented: whether a long or a stereo M4A is handled differently. The sample rate and channel count of our "
    "recordings were not measured."])

# ------------------------------------------------------------------ SpeechRecognizer
S += [P("2. Android SpeechRecognizer", H1),
      table([["Item", "Documented (%s, %s)" % (SR, RI)],
             ["Recognizer", "createOnDeviceSpeechRecognizer from API 31 (marked deprecated in favour of EXTRA_PREFER_OFFLINE, which 'may have no effect'). "
                            "Calls on the main thread; RECORD_AUDIO permission."],
             ["Language and model", "checkRecognitionSupport and triggerModelDownload from API 33; download progress callbacks from API 34."],
             ["Own audio", "EXTRA_AUDIO_SOURCE from API 33: an open ParcelFileDescriptor; defaults 16-bit PCM, 16 kHz, mono; rate and channel count can be declared. "
                           "It takes no MP4 or M4A, as far as documented."],
             ["Long audio", "EXTRA_SEGMENTED_SESSION from API 33; with the audio source the session ends 'when and only when the audio is closed'. May have no effect."],
             ["Risk", "If the recognizer does not support the audio source, it 'will open the mic'. No query for this support is documented."],
             ["Length, speed, punctuation", "Length and speed not documented. A formatting extra exists and 'may have no effect'."]],
            [34, 140]),
      P("For a finished recording this route needs more of our own code: decode AAC with MediaCodec to PCM, then convert "
        "to the declared format. MediaCodec does not document resampling or downmixing. Media3 has %s and %s; their use "
        "outside a player is not described. Because of this and the microphone fallback, ML Kit is the first candidate." % (
            a(AD + "/reference/androidx/media3/common/audio/SonicAudioProcessor", "SonicAudioProcessor"),
            a(AD + "/reference/androidx/media3/common/audio/ChannelMixingAudioProcessor", "ChannelMixingAudioProcessor")))]

# ------------------------------------------------------------------ live
S += [P("3. During the recording", H1),
      table([["Way", "Assessment"],
             ["Recognizer opens the microphone itself (fromMic, or SpeechRecognizer without a source)",
              "The camera recording uses the microphone at the same time. The %s say two ordinary apps cannot capture at once; "
              "how they apply to the system recognition service next to CameraX is not documented." % SHARE],
             ["A second capture inside the app (AudioRecord) feeding the recognizer",
              "Two captures within one app are not covered by the pages read."],
             ["CameraX %s passes the PCM of the recording to the recognizer through a pipe" % AP,
              "Documented to 'process or inspect raw PCM audio before encoding'. Experimental, 1.8.0-alpha01. The processor must not block the audio thread. "
              "Conversion to 16 kHz mono is ours. Behaviour with pause, persistent recording and camera switching, and the build requirements "
              "of 1.8, are not documented on the pages read. ML Kit streaming mode fits a real-time source."]],
            [62, 112]),
      P("This route would give the text almost at the stop. It is worth building only if the finished-file route is too slow.")]

# ------------------------------------------------------------------ plan
S += [P("4. Measurement build", H1),
      P("Stage A: phone only", H2)]
S += bullets([
    "A separate branch and pre-release APK; not merged. No server or cloud change.",
    "A test switch in Settings, 'Transcribe on phone (English, test)'. When it is on, the app remuxes the audio after "
    "each recording and runs ML Kit while it is in the foreground; warmup() is called when recording starts.",
    "First screen of the test: checkStatus() for en-US in both modes, and the download of what is available. Every "
    "available mode is measured separately.",
    "Shown with the transcript, and written to the technical log without any text: mode, audio length, file size, "
    "audio bit rate, sample rate and channels, remux time, time to first text, <b>time from the stop button to the "
    "completed transcript</b>, error type, first run or later run, app version and device.",
    "The transcript leaves the phone only if the user shares it.",
    "Code placement under D-032: interface in <font face='Courier'>domain</font>, implementation in "
    "<font face='Courier'>data</font>, screen in <font face='Courier'>ui</font>. Effort: small to medium."])
S += [P("Test recordings", H2),
      table([["Set", "Recordings", "Purpose"],
             ["Fixed English text of about 150 words with names, places and numbers, read aloud",
              "quiet room; street noise; phone at arm's length", "exact reference for the word error rate"],
             ["Lengths", "about 20 s, 1 min, 5 min, 15 min", "speed against length; find limits"],
             ["Free speech", "3 to 5 ordinary entries", "punctuation, names, readability"],
             ["Edge cases", "aeroplane mode; one entry that mixes English and Ukrainian; pause and camera switch", "offline use; what goes wrong"]],
            [58, 62, 54]),
      P("The same recordings uploaded as usual give the gpt-transcribe text for comparison (with AI processing on).")]
S += [P("What decides", H2),
      P("Proposed thresholds, for you to confirm: median stop-to-transcript of at most 2 s for a 20 s recording, and a "
        "word error rate on the fixed text not much worse than gpt-transcribe (to be judged on the numbers). The "
        "alternative to beat is the audio-first upload of the earlier report: tags in an estimated 3 to 4 s.")]
S += [P("Stage B: tags from the text (only after stage A)", H2)]
S += bullets([
    "A server endpoint that accepts the transcript of a video, stores it, runs gpt-6-luna and returns tags and mood; "
    "the worker then skips its transcription step. This is a server change and is not part of stage A.",
    "Time of the tag call alone: not measured. Transcription and tags together took a median of 2.8 s on the server, "
    "so the tag call is within that.",
    "Effect if it works: no transcription fee ($0.0045 per audio minute), no audio sent for transcription. The video "
    "is still uploaded for backup, and tags still need a network.",
    "Open: how the app decides that a recording is English. Behaviour of the en-US recognizer on other or mixed speech "
    "is not documented, so those recordings need the server path."])

build(os.path.join(HERE, "on-device-transcription.pdf"), "Video Diary - on-device transcription",
      "Video Diary - on-device transcription, English (%s)" % DATE, S)
print("done")
