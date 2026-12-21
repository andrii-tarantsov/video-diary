#!/usr/bin/env python3
"""Builds the research PDFs in docs/research/. Requires reportlab 4.x."""
import os
from reportlab.platypus import PageBreak, Spacer
from pdfkit import P, H1, H2, TITLE, SUB, bullets, code, table, build

HERE = os.path.dirname(os.path.abspath(__file__))
DATE = "2026-12-22"


def cover(title, sub, note):
    return [Spacer(1, 35), P(title, TITLE), P(sub, SUB), Spacer(1, 10), P(note)]


# =========================================================== 1. competitors
S = cover("Competitor analysis", "Video diary and journal apps on Android and iPhone",
          "Draft, %s. Every number below was read from a vendor page or a marketplace listing (Google Play, Apple App Store) "
          "on 2026-12-21. Where a fact is not on the pages that were read, the table says 'not found'; that is not proof that the "
          "app lacks the feature. Roundup blogs and competitors' own marketing were not used for numbers." % DATE)
S += [P("1. Popularity", H1),
      table([["App", "Google Play", "Apple App Store", "Notes"],
             ["Journey", "4.2, 94.4K reviews, 5M+ downloads; released 2014-07-27; updated 2026-12-11", "4.6, 5.1K ratings",
              "Most installed on Android of the apps checked"],
             ["Day One", "4.7, 29.7K reviews, 1M+", "4.8, 119K ratings", "Vendor text: over 15 million downloads worldwide"],
             ["1 Second Everyday", "4.4, 18.2K reviews, 1M+", "4.8, 49K ratings", "Vendor text: 10 million+ downloads worldwide"],
             ["Daylee", "4.2, 645 reviews, 50K+", "not found", "Clips of 0.5 to 10 seconds"],
             ["Memovi", "1K+ downloads, no rating shown", "no rating yet", "iPhone version released 2026-10"],
             ["Video Journal: Daily Clips / Daily Diary (Gwyn Play)", "1K+ downloads", "no rating yet", ""],
             ["Video Journal: Video Diary (R. Carlotto)", "not checked", "4.4, 47 ratings", "iPhone, iPad, Mac"],
             ["Video Diary: Video Journal (Apps Farm)", "not checked", "4.3, 736 ratings", ""],
             ["Snappit", "not checked", "no rating yet", "iPhone only"],
             ["One Second Diary (F-Droid)", "not on Google Play (not found)", "no iPhone version", "Open source, no internet permission"]],
            [42, 56, 34, 42]),
      P("Download counts are bands shown by Google Play, not exact numbers. The Apple App Store shows rating counts only, so "
        "installs on iPhone cannot be compared."),
      P("2. Prices (USD, from the Apple App Store in-app purchase lists and vendor pages)", H1),
      table([["App", "Free tier", "Paid"],
             ["Day One", "Basic: unlimited text entries and journals, 1 photo per entry, 1 device, end-to-end encryption, tags and search",
              "Silver $49.99/year (about $8.99/month in the iPhone list); Gold $74.99/year; 1-month trial inside the app"],
             ["1 Second Everyday", "Record 1 second per day", "Pro $9.99/month or $49.99/year; Unlimited Backup $4.49; Remove watermark $4.99; "
                                                              "vendor page also lists a one-time lifetime Pro, price not found; 1-week trial"],
             ["Journey", "limits not stated on pages read", "$6.99/month, $49.99/year, lifetime $199 (iPhone list; other annual entries at $29.99 are unexplained)"],
             ["Video Journal: Video Diary (Carlotto)", "free to record", "Premium $5.99/month, $44.99/year, $6.99/week"],
             ["Video Diary: Video Journal (Apps Farm)", "free", "no in-app purchases listed"],
             ["Snappit", "free, 3-day trial", "Pro $24.99/year or $2.99/week"],
             ["Video Journal: Daily Diary (Gwyn Play)", "free, contains ads", "Pro at $1.99, $4.99 or $14.99 (tiers not named)"],
             ["Memovi", "3 clips per day, watermark on export", "Pro $49.99 once; Pro + Backup $27.99/year or $3.49/month; 14-day trial"],
             ["Daylee", "contains ads", "in-app purchases, prices not read"],
             ["One Second Diary", "free", "none"]],
            [40, 56, 78]),
      P("Typical range: yearly subscriptions $25 to $50; monthly $3.50 to $10; the premium tier with AI at Day One is $74.99 per year. "
        "Google Play prices were not captured (the page shows them in the visitor's local currency)."),
      P("3. Features found on vendor pages", H1),
      table([["Feature", "Day One", "1 Second Everyday", "Journey", "Video Journal (Carlotto)", "Daylee", "Memovi"],
             ["Video", "Silver and Gold, 30 media per entry", "1 s free, up to 10 s Pro", "yes (limit not found)", "any length", "clips up to 10 s",
              "daily clips"],
             ["Transcription", "audio only, Silver and Gold", "not found", "not found", "not found", "not found", "not found"],
             ["Search", "yes, tags and filters", "not found", "yes: mood, activity, favourites", "not found", "not found", "not found"],
             ["Tags", "yes", "not found", "not found on vendor pages", "not found", "emoji for mood and activity", "collections"],
             ["Mood", "not found", "not found", "yes, tracking", "yes", "yes, emoji", "not found"],
             ["Location", "yes, map view", "not found", "yes, map, weather", "not found", "yes", "yes, memory map"],
             ["Calendar", "yes", "not found", "yes", "yes", "not found", "not found"],
             ["Reminders", "yes", "yes", "yes", "yes", "not found", "yes"],
             ["Sync or backup", "sync Silver and Gold; cloud backup on Basic", "paid backup", "paid sync", "iCloud, Premium", "not found", "optional encrypted cloud"],
             ["Export", "PDF, CSV, JSON", "not found", "ePUB, DOCX, PDF", "not found", "not found", "yes"],
             ["Lock or encryption", "end-to-end, passcode, biometric", "not found", "passcode, biometric; end-to-end in paid sync", "Face ID, Premium", "not found", "not found"],
             ["AI", "Gold: chat, summaries, titles, prompts", "not found", "Pal chat companion, on-device Reflections (iOS 26)", "none claimed", "not found", "not found"]],
            [22, 28, 24, 26, 24, 24, 26]),
      P("4. What the research shows", H1)]
S += bullets([
    "<b>No checked app transcribes video and searches by what was said.</b> Day One transcribes audio recordings in its two paid tiers; "
    "nothing was found about video transcription, automatic tags from speech, or analytics over what the user said.",
    "Most video-first apps are built around a short clip per day and a compiled movie (montage, music, chapters). A long free-form spoken diary with "
    "search is a different product.",
    "Mood is a manual feature (a picker or an emoji) at Journey, Daylee and Video Journal. Day One's AI features are summaries and prompts over written text.",
    "Backup and multi-device sync are sold as the paid tier almost everywhere; this matches the plan structure already decided (D-012).",
    "Location is common (map views at Day One, Journey, Memovi, Daylee), so geolocation is an expected feature, not a differentiator."])
S += [P("5. Limits of this research", H1)]
S += bullets([
    "Listings and vendor pages only; no hands-on use of any app. Feature absence means 'not found on the pages read'.",
    "Google Play lists about 20 more video diary apps (for example Dayscene, Verbo, Dayvi, AllMoments); their pages were not opened.",
    "The official site and listings of Momento were not found; Daylee has no official site that was found.",
    "Prices are US prices from the Apple App Store lists; Google Play prices were not captured. Prices change; check before using them in a business case."])
S += [P("Sources", H2)]
S += bullets(["https://dayoneapp.com/pricing", "https://1se.co/pro/", "https://journey.cloud",
              "https://apps.apple.com/us/app/1-second-everyday/id587823548", "https://apps.apple.com/us/app/day-one-journal-private-diary/id1044867788",
              "https://apps.apple.com/us/app/journey-diary-journal/id1300202543", "https://apps.apple.com/app/id1606008204",
              "https://apps.apple.com/app/id1483531474", "https://apps.apple.com/us/app/-/id6751950429", "https://apps.apple.com/us/app/-/id6761390143",
              "https://www.memovi.app", "https://f-droid.org/en/packages/com.lukeneedham.videodiary/",
              "Google Play listings of co.onese.android, com.dayoneapp.dayone, com.journey.app, com.bringtheapp.daylee, com.timechapters.app, com.gwynplay.videojournal"])
build(os.path.join(HERE, "competitor-analysis.pdf"), "Video Diary - competitor analysis",
      "Video Diary - competitor analysis (draft, %s)" % DATE, S)

# =========================================================== 2. speech options
S = cover("Speech-to-text and tag extraction: options researched",
          "Cloud APIs, on-device recognition and self-hosted open models",
          "Background research, %s. The decision taken afterwards is D-003 in docs/decision-log.md (OpenAI gpt-transcribe, "
          "audio only, tags in a separate step); this document records what was compared before it. Prices are from vendor pages read "
          "on 2026-12-21; figures marked 'estimate' are the author's arithmetic." % DATE)
S += [P("1. Cloud speech-to-text prices", H1),
      table([["Service", "Price", "Notes"],
             ["AssemblyAI Universal-2", "$0.15 per audio hour", "99 languages including Ukrainian (by accuracy table); add-ons: entity detection +$0.08/h, topic detection +$0.15/h"],
             ["AssemblyAI STT-3.7", "$0.21 per hour", "32 languages; Ukrainian not in the list"],
             ["Google Cloud Speech-to-Text V2", "$0.016 per minute standard ($0.96/h); dynamic batch from $0.003 per minute", "Language coverage not checked"],
             ["AWS Transcribe batch", "$0.006 per minute ($0.36/h)", "Free tier 60 minutes per month for 12 months"],
             ["Gemini API, Flash-Lite models", "audio input $0.30 to $0.50 per 1M tokens, output $0.40 to $2.50 per 1M tokens; batch -50%",
              "Audio counted as 25 or 32 tokens per second (the pages disagree). Estimate: about $0.04 to $0.07 per audio hour including transcript and tags in one call"],
             ["Gemini Transcribe 1", "$1.25 input / $7.50 output per 1M tokens (about $0.0032 per minute)", "Word-level timestamps, audio up to 8 hours"],
             ["OpenAI gpt-transcribe", "$0.0045 per minute (decision log D-003)", "Chosen. Supported languages not listed in the guide; test on real recordings"]],
            [44, 62, 68]),
      P("Per user, 30 minutes of audio per month (estimate): Gemini Flash-Lite about $0.03; AssemblyAI Universal-2 $0.075; AWS $0.18; "
        "gpt-transcribe $0.135 (30 x $0.0045)."),
      P("2. Review of an external concept note", H1)]
S += bullets([
    "The claim that Google's Video Intelligence API is deprecated is correct: support ends 2026-09-14 and the service shuts down 2027-09-14; Google recommends Gemini.",
    "The note treats a multimodal API and 'speech-to-text plus a tagger' as mutually exclusive. They combine: one Gemini call can return a transcript and tags, "
    "or a speech service can feed the search index while a language model produces the tags (the route chosen in D-003 and D-004).",
    "'3 to 7 tags is optimal' has no source; it is a product choice (D-002 uses 3 to 7).",
    "AWS Bedrock Data Automation and Azure Video Indexer were not checked."])
S += [P("3. On the phone", H1)]
S += bullets([
    "<b>ML Kit GenAI Speech Recognition</b> (beta, no SLA): Basic mode runs on Android 12 and later; it accepts audio files; Ukrainian is not in its language list. "
    "Advanced mode (Gemini Nano) is limited to Pixel 10 and 11 and a short list of chipsets. Word timing works for streaming sources only.",
    "<b>Android SpeechRecognizer</b>: an on-device recognizer exists from API 31; the reference marks the on-device factory method deprecated and points to "
    "the offline preference extra. File transcription through it was not confirmed.",
    "Whisper on the phone and tag extraction with a phone-sized model were not researched."])
S += [P("4. Self-hosting open models", H1),
      table([["Model", "Licence", "Languages", "Resources"],
             ["Qwen3-ASR-1.7B", "Apache-2.0", "30 languages and 22 Chinese dialects; Ukrainian not included",
              "vLLM supported; leaderboard throughput 147.9x real time (GPU not named); no VRAM figure published"],
             ["Qwen3-Omni-30B-A3B", "Apache-2.0", "19 speech languages; Ukrainian not included",
              "BF16 minimum 78.9 GB for 15 s of video, 144.8 GB for 120 s; no smaller model"],
             ["Whisper large-v3", "Apache-2.0", "99 languages; Ukrainian included (tokenizer list)", "1.55B parameters; WER for Ukrainian not read"],
             ["Qwen3-4B-Instruct-2507 (tags)", "Apache-2.0", "language list not on the card", "4B parameters; quality for Ukrainian must be tested"]],
            [38, 20, 56, 60]),
      P("Qwen3-ASR benchmark numbers are the authors' own: on a 12-language set 4.90 against 5.27 for Whisper large-v3, "
        "on a 10-language set without some of those languages 12.60 against 8.16 (Qwen worse). No Ukrainian figure exists."),
      P("Break-even estimate (GPU prices from third-party price lists: L4 about $0.43 per hour, A100 80 GB about $2.49 per hour). "
        "One L4 running all month costs about $314. At 30 minutes of audio per user per month it beats a $0.15-per-hour API from roughly 4,200 active users "
        "and a $0.065-per-hour API from roughly 9,700, if the 148x speed holds on real recordings (unverified). "
        "Qwen3-Omni for video needs an 80 GB class GPU, roughly $1,800 per month round the clock.")]
S += [P("5. Conclusions", H1)]
S += bullets([
    "Ukrainian excludes both Qwen speech models; Whisper large-v3 covers it, and gpt-transcribe must be tested on Ukrainian recordings.",
    "Self-hosting pays only after thousands of active users; before that a cloud API costs less in total.",
    "The processing step is behind two interfaces (Transcriber, Tagger), so the provider can change without changing the data model."])
build(os.path.join(HERE, "speech-and-tags-research.pdf"), "Video Diary - speech-to-text and tag options",
      "Video Diary - speech and tags research (%s)" % DATE, S)

# =========================================================== 3. analytics concept
S = cover("Personal analytics over the diary", "Concept: questions about mentions, moods and topics",
          "Concept for review, %s. Not yet in the design document or the decision log. Nothing here was measured; accuracy and cost "
          "figures do not exist yet." % DATE)
S += [P("1. What the user wants to ask", H1)]
S += bullets(['"When did I last talk about my grandmother?" (an entity: first, last, count, list of videos)',
              '"How often this month was I worried about the vacation?" (an emotion about a topic, counted over time)',
              'Questions to an assistant that finds relevant moments even when no tag was set (semantic search, phase 3 of the design)'])
S += [P("2. How mood and emotion are determined", H1),
      table([["Source", "Used?", "Reason"],
             ["Transcript text, classified by a language model into one overall mood per video", "Yes, first version",
              "The user's examples are stated in words; no video is needed; runs in the same processing step as tags; consistent with D-003 (video is not sent to a model)"],
             ["Manual mood choice at save (one tap, for example five emoji)", "Yes",
              "Gives ground truth; the share of recordings where the model agrees with the user is a measurable quality figure on the user's own data"],
             ["Facial expression from video", "No", "Needs video sent to a model, higher cost, more sensitive data (the legal treatment of face analysis in the US was not checked)"],
             ["Tone of voice from audio", "Not now", "gpt-transcribe returns text only (D-003); an audio-emotion model was not researched"]],
            [64, 22, 88]),
      P("Limit: a label derived from text reflects what was said, not necessarily what the person felt. It is shown as an estimate, never as a diagnosis."),
      P("3. Data model and processing", H1),
      P("A new processing step <i>extract</i> runs after transcription (it can be the same model call as the tags in D-004). It sets one overall mood per video and writes the mentioned people, relatives, places and topics to a new table. The model gives only the overall mood; no supporting phrase is stored (user decision, 2026-12-22):"),
      code("""
videos (added columns)
  mood_model    canonical mood key, e.g. 'mood:anxious' (one overall value, may be null)
  mood_user     the user's own choice at save or later (takes precedence in every report)

video_insights
  id            uuid PK
  video_id      uuid FK -> videos
  kind          'entity' | 'topic'
  key           canonical, language-neutral key, e.g. 'relative:grandmother', 'topic:vacation'
  label         text as shown to the user (language of the recording, D-008)
  confidence    real
  user_override boolean  (the user corrected or removed the label)
  created_at    timestamptz
"""),
      P("Canonical keys (for topics, entities and moods) make counts work across languages: a recording in one language and another in a second language both map to the same key, "
        "which avoids the duplicate-tag consequence recorded under D-008. Transcripts are kept permanently, so changing the list of keys re-runs "
        "extraction over stored text, which is cheaper than transcribing the audio again."),
      P("4. API additions", H1),
      table([["Endpoint", "Purpose"],
             ["GET /v1/insights/mentions?key=relative:grandmother", "first, last, count, list of videos for one entity or topic"],
             ["GET /v1/insights/series?mood=mood:anxious&topic=topic:vacation&from=&to=&group_by=month", "counts per period; a video counts when it has the topic and its mood (user choice first, otherwise the model) matches"],
             ["PATCH /v1/videos/{id}  { mood_user }  and /insights/{insight_id}", "user sets the mood or corrects or removes a label"],
             ["DELETE /v1/me/insights", "removes every derived label and model mood of the account"],
             ["PATCH /v1/me  { insights_enabled: true }", "separate opt-in, in addition to ai_processing_enabled"]],
            [86, 88]),
      P("The assistant turns a natural-language question into calls to these endpoints; it does not read every transcript, so accuracy does not degrade with archive size."),
      P("5. Privacy", H1)]
S += bullets(["Moods are sensitive data about the user's state. They need their own opt-in, are stored per user only, and are deleted with the account or on request.",
              "Moods and labels are shown as estimates and can be corrected; corrections are kept (mood_user, user_override) and not overwritten by reprocessing.",
              "Legal review (US state laws, Apple and Google policy on health-related claims) was not done."])
S += [P("6. Open items", H1)]
S += bullets(["Which model extracts the mood, entities and topics, and how well it works on Ukrainian and English recordings (D-004 leaves the tag model open).",
              "The list of mood keys and the mood emoji set.",
              "Cost: the extra output tokens of one more extraction in the tag call were not measured.",
              "Whether the analytics belong to a paid plan (D-012)."])
build(os.path.join(HERE, "personal-analytics-concept.pdf"), "Video Diary - personal analytics concept",
      "Video Diary - personal analytics concept (%s)" % DATE, S)
print("done")
