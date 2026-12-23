"""Builds processing-variants.pdf: one sequence diagram per processing variant and for search.
Run: python build_variants_pdf.py"""
import os

from reportlab.graphics.shapes import Drawing, Line, Polygon, Rect, String
from reportlab.lib import colors
from reportlab.platypus import CondPageBreak, PageBreak, Spacer

from research.pdfkit import BODY, H1, H2, SUB, TITLE, P, bullets, build, table

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "processing-variants.pdf")
WIDTH = 493
NAVY = colors.HexColor("#1f2a5a")

# Participants: key -> (label, fill)
WHO = {
    "app": ("Phone app", "#e3ecff"),
    "asr": ("Speech recognizer\n(on the phone)", "#e3ecff"),
    "api": ("API server\n(Cloud Run)", "#e7f6e7"),
    "worker": ("Worker\n(Cloud Run)", "#e7f6e7"),
    "files": ("File storage\n(Google)", "#f3f3f3"),
    "db": ("Database\n(Cloud SQL)", "#f3f3f3"),
    "openai": ("OpenAI", "#fff0dc"),
    "google": ("Google\nVertex AI", "#fff0dc"),
}


def sequence(participants, steps):
    """steps: (from, to, text) is an arrow, (who, None, text) is work of one participant."""
    step_h, head_h = 25, 32
    height = head_h + 14 + step_h * len(steps)
    d = Drawing(WIDTH, height)
    slot = WIDTH / len(participants)
    x = {key: slot * (i + 0.5) for i, key in enumerate(participants)}
    for key in participants:
        label, fill = WHO[key]
        box_w = min(slot - 6, 92)
        d.add(Rect(x[key] - box_w / 2, height - head_h, box_w, head_h - 2, rx=4, ry=4,
                   fillColor=colors.HexColor(fill), strokeColor=NAVY, strokeWidth=0.9))
        lines = label.split("\n")
        for i, line in enumerate(lines):
            d.add(String(x[key], height - head_h / 2 + (len(lines) - 1) * 4.6 - i * 9.2 - 3.5, line,
                         fontName="Helvetica-Bold", fontSize=7.6, textAnchor="middle"))
        d.add(Line(x[key], height - head_h, x[key], 4, strokeColor=colors.HexColor("#b9c0dc"), strokeWidth=0.8,
                   strokeDashArray=[2, 2]))
    y = height - head_h - 20
    for number, (a, b, text) in enumerate(steps, 1):
        label = "%d. %s" % (number, text)
        size = 7.2
        w = len(label) * size * 0.47
        if b is None:
            left = max(1, min(x[a] - w / 2 - 4, WIDTH - w - 9))
            d.add(Rect(left, y - 5, w + 8, 14, rx=2, ry=2, fillColor=colors.HexColor("#fffbe0"),
                       strokeColor=colors.HexColor("#c9b866"), strokeWidth=0.6))
            d.add(String(left + (w + 8) / 2, y - 0.5, label, fontName="Helvetica", fontSize=size,
                         textAnchor="middle"))
        else:
            x1, x2 = x[a], x[b]
            d.add(Line(x1, y - 3, x2, y - 3, strokeColor=colors.black, strokeWidth=0.9))
            s = 1 if x2 > x1 else -1
            d.add(Polygon([x2, y - 3, x2 - s * 6, y, x2 - s * 6, y - 6], fillColor=colors.black, strokeWidth=0))
            centre = max(w / 2 + 2, min((x1 + x2) / 2, WIDTH - w / 2 - 2))
            d.add(Rect(centre - w / 2, y, w, 9, fillColor=colors.white, strokeWidth=0, strokeColor=None))
            d.add(String(centre, y + 1.5, label, fontName="Helvetica", fontSize=size, textAnchor="middle"))
        y -= step_h
    return d


def variant(title, summary, participants, steps, notes):
    return [CondPageBreak(80 + 25 * len(steps)), P(title, H2), P(summary), sequence(participants, steps),
            *bullets(notes), Spacer(1, 8)]


story = [
    P("Video Diary: processing variants", TITLE),
    P("Who takes part and what goes where, for every variant selectable in Settings, and for search", SUB),
    Spacer(1, 6),
    table([
        ["Variant", "Speech to text", "Tags and mood", "Leaves the phone before tags appear", "State, 2026-12-23"],
        ["A. Server (as today)", "OpenAI, called by the worker", "OpenAI, called by the worker", "The whole video",
         "Works"],
        ["B. Audio first", "OpenAI, called by the API server", "OpenAI, called by the API server", "Audio only",
         "Server written and tested; app not yet"],
        ["C. Phone, after Stop", "On the phone", "OpenAI, called by the API server", "Text only",
         "Server written and tested; app not yet"],
        ["D. Phone, while recording", "On the phone", "OpenAI, called by the API server", "Text only",
         "Server written and tested; app not yet. Needs an alpha camera library"],
        ["E. Phone and ChatGPT sign-in", "On the phone", "OpenAI, called by the phone", "Text only",
         "Server written and tested; app not yet. Sign-in on Android is not documented"],
    ], [34, 33, 36, 30, 41]),
    Spacer(1, 6),
    P("In every variant the video itself is also uploaded for backup, on Wi-Fi only if that setting is on. In B to E "
      "the text or audio goes out at once, also over mobile data. The diagrams of B to E leave that upload out. "
      "In C and D the recognizer is given a language; it does not choose one by itself."),
]

story += [PageBreak(), P("Processing variants", H1)]
story += variant(
    "A. Server does everything (today)", "Tags appear after the whole video has been uploaded and processed.",
    ["app", "api", "files", "worker", "openai"],
    [("app", "api", "new video record"),
     ("app", "files", "video file (waits for Wi-Fi if set)"),
     ("app", "api", "upload complete"),
     ("api", "worker", "task: process this video"),
     ("worker", "files", "read the video, store the audio"),
     ("worker", "openai", "audio"),
     ("openai", "worker", "text and detected language"),
     ("worker", "openai", "text"),
     ("openai", "worker", "tags and mood"),
     ("app", "api", "asks for changes, gets tags")],
    ["Median 2.8 s for transcription and tags on the server; upload time comes on top."])
story += variant(
    "B. Audio first", "The phone sends only the sound and gets the tags in the same answer.",
    ["app", "api", "openai", "db"],
    [("app", None, "takes the audio out of the video"),
     ("app", "api", "audio (a small file)"),
     ("api", "openai", "audio"),
     ("openai", "api", "text and detected language"),
     ("api", "openai", "text"),
     ("openai", "api", "tags and mood"),
     ("api", "db", "store text, tags, mood"),
     ("api", "app", "tags and mood")],
    ["The API server may need a few seconds to start if it has been idle."])
story += variant(
    "C. Speech to text on the phone, after Stop", "No audio leaves the phone for transcription.",
    ["app", "asr", "api", "openai", "db"],
    [("app", None, "takes the audio out of the video"),
     ("app", "asr", "audio file and language"),
     ("asr", "app", "text"),
     ("app", "api", "text"),
     ("api", "openai", "text"),
     ("openai", "api", "tags and mood"),
     ("api", "db", "store text, tags, mood"),
     ("api", "app", "tags and mood")],
    ["Two recognizers to compare: ML Kit (beta) and the Android system recognizer."])
story += variant(
    "D. Speech to text on the phone, while recording", "The text is almost ready when you press Stop.",
    ["app", "asr", "api", "openai", "db"],
    [("app", "asr", "live audio during the recording"),
     ("asr", "app", "text, piece by piece"),
     ("app", None, "Stop: the text is complete"),
     ("app", "api", "text"),
     ("api", "openai", "text"),
     ("openai", "api", "tags and mood"),
     ("api", "db", "store text, tags, mood"),
     ("api", "app", "tags and mood")],
    ["The live audio comes from an experimental part of the camera library (alpha release)."])
story += variant(
    "E. The phone asks OpenAI itself, with your ChatGPT sign-in",
    "Tags are paid from your ChatGPT Plus or Pro plan. Speech to text stays on the phone, because the plan does not "
    "cover transcription.",
    ["app", "asr", "openai", "api", "db"],
    [("app", "openai", "sign in once, in the browser"),
     ("app", "asr", "audio and language"),
     ("asr", "app", "text"),
     ("app", "openai", "text"),
     ("openai", "app", "tags and mood"),
     ("app", "api", "text, tags, mood (for search and backup)"),
     ("api", "db", "store")],
    ["For a paid app OpenAI asks for an application form; this variant is a test with your own account."])

story += [CondPageBreak(400), P("Search with an answer", H1),
          P("You type a question. The answer comes with the recordings it rests on. Two embedding models can be "
            "compared: OpenAI and Google. An embedding is a list of numbers that is close to another one when the "
            "meaning is close.")]
story += variant(
    "Question and answer", "Recordings that are not indexed yet are indexed at the start of the first question.",
    ["app", "api", "db", "google", "openai"],
    [("app", "api", "question"),
     ("api", "db", "read new or changed transcripts"),
     ("api", "openai", "transcripts, question (OpenAI model)"),
     ("api", "google", "or the same to the Google model"),
     ("api", "db", "store vectors; search by meaning and words"),
     ("api", "openai", "question and the 8 best passages"),
     ("openai", "api", "answer with references"),
     ("api", "app", "answer and matching recordings")],
    ["State, 2026-12-23: server written and tested; app screen not yet; not deployed yet.",
     "Each account is searched separately."])

build(OUT, "Video Diary: processing variants", "Video Diary - processing variants (2026-12-23)", story)
print(OUT)
