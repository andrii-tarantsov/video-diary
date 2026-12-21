#!/usr/bin/env python3
"""Builds docs/backend-design.pdf (Video Diary backend design). Requires reportlab 4.x."""
import math
import os
from reportlab.lib import colors
from reportlab.lib.enums import TA_LEFT
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.graphics.shapes import Drawing, Line, Polygon, Rect, String, PolyLine
from reportlab.platypus import (BaseDocTemplate, Frame, KeepTogether, PageBreak, PageTemplate,
                                Paragraph, Preformatted, Spacer, Table, TableStyle)

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "backend-design.pdf")

# ---------------------------------------------------------------- styles
ss = getSampleStyleSheet()
BODY = ParagraphStyle("body", parent=ss["Normal"], fontName="Helvetica", fontSize=9.2, leading=12.6, spaceAfter=4)
SMALL = ParagraphStyle("small", parent=BODY, fontSize=8, leading=10.4, spaceAfter=0)
CELL = ParagraphStyle("cell", parent=BODY, fontSize=8, leading=10.2, spaceAfter=0)
CELLB = ParagraphStyle("cellb", parent=CELL, fontName="Helvetica-Bold")
H1 = ParagraphStyle("h1", parent=ss["Heading1"], fontName="Helvetica-Bold", fontSize=15, leading=19,
                    spaceBefore=6, spaceAfter=6, textColor=colors.HexColor("#1f2a5a"), keepWithNext=1)
H2 = ParagraphStyle("h2", parent=ss["Heading2"], fontName="Helvetica-Bold", fontSize=11.2, leading=14,
                    spaceBefore=8, spaceAfter=3, textColor=colors.HexColor("#1f2a5a"), keepWithNext=1)
TITLE = ParagraphStyle("title", parent=H1, fontSize=26, leading=31, spaceAfter=8)
SUB = ParagraphStyle("sub", parent=BODY, fontSize=12, leading=16, textColor=colors.HexColor("#444444"))
CODE = ParagraphStyle("code", fontName="Courier", fontSize=7.3, leading=8.8)
BUL = ParagraphStyle("bul", parent=BODY, leftIndent=12, bulletIndent=2, spaceAfter=2)
CAP = ParagraphStyle("cap", parent=BODY, fontSize=8, leading=10, textColor=colors.HexColor("#555555"), spaceAfter=8)

NAVY = colors.HexColor("#1f2a5a")
LIGHT = colors.HexColor("#eef1fb")
GRID = colors.HexColor("#b9c0dc")


def esc(t):
    return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def P(t, st=BODY):
    return Paragraph(t, st)


def bullets(items):
    return [Paragraph(i, BUL, bulletText="-") for i in items]


def code(t):
    box = Table([[Preformatted(t.strip("\n"), CODE)]], colWidths=[174 * mm])
    box.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), colors.HexColor("#f5f6fa")),
                             ("BOX", (0, 0), (-1, -1), 0.4, GRID), ("LEFTPADDING", (0, 0), (-1, -1), 6),
                             ("TOPPADDING", (0, 0), (-1, -1), 4), ("BOTTOMPADDING", (0, 0), (-1, -1), 4)]))
    return box


def table(rows, widths, head=True, zebra=True):
    data = []
    for r, row in enumerate(rows):
        data.append([Paragraph(c, CELLB if (head and r == 0) else CELL) if isinstance(c, str) else c for c in row])
    t = Table(data, colWidths=[w * mm for w in widths], repeatRows=1 if head else 0)
    st = [("GRID", (0, 0), (-1, -1), 0.3, GRID), ("VALIGN", (0, 0), (-1, -1), "TOP"),
          ("LEFTPADDING", (0, 0), (-1, -1), 4), ("RIGHTPADDING", (0, 0), (-1, -1), 4),
          ("TOPPADDING", (0, 0), (-1, -1), 3), ("BOTTOMPADDING", (0, 0), (-1, -1), 3)]
    if head:
        st.append(("BACKGROUND", (0, 0), (-1, 0), LIGHT))
    if zebra:
        for i in range(2 if head else 1, len(rows), 2):
            st.append(("BACKGROUND", (0, i), (-1, i), colors.HexColor("#fafbfe")))
    t.setStyle(TableStyle(st))
    return t


# ---------------------------------------------------------------- diagram helpers
def box(d, x, y, w, h, label, fill="#eef1fb", stroke="#1f2a5a", size=7.6, bold=False, dash=False):
    r = Rect(x, y, w, h, rx=4, ry=4, fillColor=colors.HexColor(fill), strokeColor=colors.HexColor(stroke), strokeWidth=0.9)
    if dash:
        r.strokeDashArray = [3, 2]
    d.add(r)
    lines = label.split("\n")
    lh = size + 2
    y0 = y + h / 2 + (len(lines) - 1) * lh / 2 - size * 0.35
    for i, ln in enumerate(lines):
        d.add(String(x + w / 2, y0 - i * lh, ln, fontName="Helvetica-Bold" if (bold or i == 0) else "Helvetica",
                     fontSize=size, textAnchor="middle", fillColor=colors.HexColor("#111111")))


def arrow(d, pts, label=None, lx=None, ly=None, dash=False, color="#333333", size=6.6, anchor="middle"):
    col = colors.HexColor(color)
    pl = PolyLine([c for p in pts for c in p], strokeColor=col, strokeWidth=0.9)
    if dash:
        pl.strokeDashArray = [3, 2]
    d.add(pl)
    (x1, y1), (x2, y2) = pts[-2], pts[-1]
    ang = math.atan2(y2 - y1, x2 - x1)
    L, W = 6, 2.6
    bx, by = x2 - L * math.cos(ang), y2 - L * math.sin(ang)
    d.add(Polygon([x2, y2, bx + W * math.sin(ang), by - W * math.cos(ang), bx - W * math.sin(ang),
                   by + W * math.cos(ang)], fillColor=col, strokeColor=col, strokeWidth=0.3))
    if label:
        if lx is None:
            lx, ly = (pts[0][0] + pts[1][0]) / 2, (pts[0][1] + pts[1][1]) / 2 + 3
        d.add(String(lx, ly, label, fontName="Helvetica", fontSize=size, textAnchor=anchor, fillColor=colors.HexColor("#222222")))


def architecture():
    d = Drawing(500, 345)
    box(d, 10, 150, 95, 60, "Android app\nCameraX, Room\nMedia3 player", "#e8f5e9", "#2e7d32")
    box(d, 160, 290, 130, 40, "Identity Platform\n(Google sign-in, ID tokens)", "#fff8e1", "#b26a00")
    box(d, 160, 170, 130, 55, "API service\nCloud Run, Kotlin/Ktor\nREST /v1", bold=True)
    box(d, 350, 290, 130, 40, "Cloud SQL\nPostgreSQL", "#e3f2fd", "#1565c0")
    box(d, 350, 170, 130, 55, "Cloud Storage\nprivate buckets\noriginals, thumbs, audio", "#e3f2fd", "#1565c0")
    box(d, 160, 85, 130, 40, "Cloud Tasks\nprocessing queue", "#e3f2fd", "#1565c0")
    box(d, 350, 75, 130, 55, "Worker service\nCloud Run + ffmpeg\nthumbnail, audio, STT, tags", bold=True)
    box(d, 350, 8, 130, 40, "AI providers (external)\nSTT + tag extraction", "#fce4ec", "#ad1457", dash=True)
    box(d, 160, 8, 130, 40, "Cloud Logging\nand Monitoring", "#f3f3f3", "#666666")
    arrow(d, [(105, 200), (160, 305)], "1 sign-in", 112, 262, anchor="start")
    arrow(d, [(105, 190), (160, 197)], None)
    d.add(String(108, 176, "2 REST", fontName="Helvetica", fontSize=6.6, fillColor=colors.HexColor("#222222")))
    arrow(d, [(57, 150), (57, 140), (380, 140), (380, 170)], "3 direct upload / signed playback URLs", 70, 143, anchor="start", color="#2e7d32")
    arrow(d, [(290, 215), (350, 300)], None)
    arrow(d, [(290, 198), (350, 198)], "sign, verify", 320, 201)
    arrow(d, [(225, 170), (225, 125)], "enqueue", 229, 148, anchor="start")
    arrow(d, [(290, 105), (350, 105)], "OIDC push", 320, 108)
    arrow(d, [(440, 130), (440, 170)], None)
    arrow(d, [(480, 100), (495, 100), (495, 310), (480, 310)], None)
    arrow(d, [(415, 75), (415, 48)], "audio / text", 419, 58, anchor="start", dash=True)
    arrow(d, [(290, 330), (350, 330)], None, color="#ffffff")
    arrow(d, [(225, 290), (225, 225)], "verify token", 229, 262, anchor="start", dash=True, color="#b26a00")
    return d


def sequence(parts, msgs, width=500, row=24, top=18):
    h = top + 20 + row * (len(msgs) + 1)
    d = Drawing(width, h)
    n = len(parts)
    xs = [width * (i + 0.5) / n for i in range(n)]
    for x, name in zip(xs, parts):
        box(d, x - 42, h - 18, 84, 16, name, size=7.2, bold=True)
        ln = Line(x, h - 18, x, 4, strokeColor=colors.HexColor("#9aa3c7"), strokeWidth=0.6)
        ln.strokeDashArray = [2, 2]
        d.add(ln)
    y = h - 18 - row * 0.9

    def label(x, yy, text, anchor):
        w = len(text) * 3.35
        x0 = x - w / 2 if anchor == "middle" else (x if anchor == "start" else x - w)
        d.add(Rect(x0 - 1, yy - 2, w + 2, 8.5, fillColor=colors.white, strokeColor=None))
        d.add(String(x, yy, text, fontName="Helvetica", fontSize=6.6, textAnchor=anchor))

    for i, (a, b, text, dash) in enumerate(msgs):
        xa, xb = xs[a], xs[b]
        t = "%d %s" % (i + 1, text)
        if a == b:
            if xa > width * 0.7:
                arrow(d, [(xa, y), (xa - 26, y), (xa - 26, y - 9), (xa - 2, y - 9)], None)
                label(xa - 30, y - 6, t, "end")
            else:
                arrow(d, [(xa, y), (xa + 26, y), (xa + 26, y - 9), (xa + 2, y - 9)], None)
                label(xa + 30, y - 6, t, "start")
            y -= row
            continue
        arrow(d, [(xa, y), (xb, y)], None, dash=dash)
        label((xa + xb) / 2, y + 3, t, "middle")
        y -= row
    return d


def state_machine():
    d = Drawing(500, 175)
    box(d, 5, 120, 70, 34, "created", "#fff8e1", "#b26a00")
    box(d, 100, 120, 70, 34, "uploading")
    box(d, 195, 120, 70, 34, "uploaded")
    box(d, 290, 120, 70, 34, "processing")
    box(d, 385, 120, 90, 34, "ready", "#e8f5e9", "#2e7d32")
    box(d, 195, 45, 90, 34, "upload_expired", "#fce4ec", "#ad1457")
    box(d, 310, 45, 90, 34, "failed", "#fce4ec", "#ad1457")
    box(d, 385, 0, 100, 30, "deleted (soft)", "#f3f3f3", "#666666")
    arrow(d, [(75, 137), (100, 137)], None)
    arrow(d, [(170, 137), (195, 137)], None)
    d.add(String(182, 158, "complete", fontName="Helvetica", fontSize=6.6, textAnchor="middle"))
    arrow(d, [(265, 137), (290, 137)], None)
    arrow(d, [(360, 137), (385, 137)], None)
    arrow(d, [(135, 120), (135, 62), (195, 62)], "session expired (7 days)", 140, 100, anchor="start", dash=True)
    arrow(d, [(325, 120), (355, 79)], "step failed", 342, 100, anchor="start", dash=True)
    arrow(d, [(430, 120), (430, 30)], "user delete", 434, 70, anchor="start", dash=True)
    d.add(String(5, 8, "any state -> deleted on user delete; reprocess: failed/ready -> processing",
                 fontName="Helvetica-Oblique", fontSize=6.8))
    return d


def er():
    d = Drawing(500, 330)

    def table_box(x, y, w, title, cols):
        h = 14 + 8.6 * len(cols) + 4
        d.add(Rect(x, y, w, h, rx=3, ry=3, fillColor=colors.white, strokeColor=NAVY, strokeWidth=0.9))
        d.add(Rect(x, y + h - 14, w, 14, rx=3, ry=3, fillColor=LIGHT, strokeColor=NAVY, strokeWidth=0.9))
        d.add(String(x + 4, y + h - 10, title, fontName="Helvetica-Bold", fontSize=7.4))
        for i, c in enumerate(cols):
            d.add(String(x + 4, y + h - 23 - i * 8.6, c, fontName="Courier", fontSize=6.3))
        return h

    table_box(5, 205, 150, "users", ["id uuid PK (= auth uid)", "email", "plan", "ai_processing_enabled",
                                     "location_precision", "language_hint", "created_at, deleted_at"])
    table_box(185, 150, 165, "videos", ["id uuid PK (client-generated)", "user_id FK", "status, version",
                                         "recorded_at, duration_ms", "size_bytes, content_type", "object_key, crc32c",
                                         "lat, lon, precision, place_name", "title, note", "created_at, updated_at, deleted_at"])
    table_box(380, 255, 115, "video_tags", ["video_id FK", "tag_id FK", "source (user|auto)", "confidence"])
    table_box(380, 190, 115, "tags", ["id PK", "user_id FK", "name (unique per user)", "color_index"])
    table_box(380, 60, 115, "transcripts", ["video_id PK FK", "language", "text", "tsv (full text index)",
                                            "provider, model"])
    table_box(185, 30, 165, "processing_jobs", ["id PK", "video_id FK", "step (audio|thumb|stt|tags|index)",
                                                 "status, attempts", "error, updated_at"])
    table_box(5, 70, 150, "usage_monthly", ["user_id FK", "month", "storage_bytes", "ai_seconds", "(PK user_id, month)"])
    arrow(d, [(80, 205), (80, 190), (185, 190)], "1..n", 120, 193)
    arrow(d, [(350, 235), (380, 265)], "1..n", 352, 262, size=6, anchor="start")
    arrow(d, [(437, 255), (437, 238)], None)
    d.add(String(441, 243, "n..1", fontName="Helvetica", fontSize=6))
    arrow(d, [(350, 185), (380, 120)], "1..1", 364, 158, size=6, anchor="start")
    arrow(d, [(268, 150), (268, 91)], "1..n", 272, 120, size=6, anchor="start")
    arrow(d, [(30, 205), (30, 131)], "1..n", 34, 165, size=6, anchor="start", dash=True)
    return d


def fig(d, caption):
    return KeepTogether([d, P(caption, CAP)])


# ---------------------------------------------------------------- cost model (all arithmetic in one place)
MB_PER_MIN = 60.0                        # ASSUMPTION: 8 Mbit/s video, 1 MB = 10^6 bytes
VIDEOS_PER_MONTH = 30                    # ASSUMPTION: 1 video per day
MIN_PER_VIDEO = 1.0                      # ASSUMPTION
GIB = 2 ** 30
GCS_STD_GIB_MONTH = 0.000027397 * 730    # page: $0.000027397 per GiB-hour, us-central1
GCS_NEARLINE_GIB_MONTH = 0.000013699 * 730
GCS_EGRESS_GIB = 0.12                    # page: first 10 TiB, worldwide excl. Asia/Australia
R2_GB_MONTH = 0.0185                     # page: new subscriptions
AI_MONTHLY_PER_USER = 30 * (0.0045 + 0.0009)  # gpt-transcribe per minute + estimated tag extraction
VIEW_GIB_MONTH = 2.0                     # ASSUMPTION: streamed per user per month
stored_gb_12m = MB_PER_MIN * MIN_PER_VIDEO * VIDEOS_PER_MONTH * 12 / 1000.0
stored_gib_12m = stored_gb_12m * 1e9 / GIB


def money(x):
    return "$%s" % format(x, ",.0f") if x >= 100 else "$%.2f" % x


cost_rows = [["Users", "Stored after 12 months", "Storage GCS Standard", "Storage at 2.5 Mbit/s",
              "Egress (2 GiB/user/month)", "AI (STT + tags)"]]
for users in (1000, 10000, 100000):
    st = users * stored_gib_12m * GCS_STD_GIB_MONTH
    st_low = st * 2.5 / 8.0
    eg = users * VIEW_GIB_MONTH * GCS_EGRESS_GIB
    ai = users * AI_MONTHLY_PER_USER
    pb = users * stored_gb_12m / 1e6
    cost_rows.append(["{:,}".format(users), "%.2f TB" % (users * stored_gb_12m / 1000.0) if pb < 1 else "%.2f PB" % pb,
                      money(st) + " / month", money(st_low) + " / month", money(eg) + " / month", money(ai) + " / month"])
per_user_storage = stored_gib_12m * GCS_STD_GIB_MONTH
per_user_r2 = stored_gb_12m * R2_GB_MONTH


# ---------------------------------------------------------------- document
def footer(canv, doc):
    canv.saveState()
    canv.setFont("Helvetica", 7.5)
    canv.setFillColor(colors.HexColor("#666666"))
    canv.drawString(18 * mm, 10 * mm, "Video Diary - backend design (draft, 2026-12-22)")
    canv.drawRightString(A4[0] - 18 * mm, 10 * mm, "Page %d" % doc.page)
    canv.restoreState()


doc = BaseDocTemplate(OUT, pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm, topMargin=16 * mm,
                      bottomMargin=17 * mm, title="Video Diary - backend design", author="Video Diary project")
doc.addPageTemplates([PageTemplate(id="p", frames=[Frame(doc.leftMargin, doc.bottomMargin, doc.width, doc.height,
                                                        leftPadding=0, rightPadding=0, topPadding=0, bottomPadding=0)],
                                   onPage=footer)])
S = []

# ---- title
S += [Spacer(1, 40 * mm), P("Video Diary", TITLE), P("Backend design: storage, processing, search and API", SUB),
      Spacer(1, 6 * mm),
      P("Status: draft, updated 2026-12-22. Prices were read from the vendors' own pages on 2026-12-21 and can change; "
        "items that were not verified are listed in section 10.", BODY),
      Spacer(1, 10 * mm),
      table([["Decision", "Recommendation"],
             ["Cloud", "Google Cloud Platform, first region in the USA; accounts and subscriptions: section 12"],
             ["Compute", "Cloud Run (API service and worker service, scale to zero)"],
             ["Video storage", "Cloud Storage, private buckets, resumable uploads direct from the phone, signed playback URLs"],
             ["Database", "Cloud SQL for PostgreSQL (metadata, transcripts, full-text index)"],
             ["Auth", "Identity Platform (Google sign-in), backend verifies ID tokens"],
             ["Async processing", "Cloud Tasks pushing to the worker service"],
             ["AI (STT, tags)", "Transcription: OpenAI gpt-transcribe. Tags: from the transcript by a text model (not chosen yet). Interfaces Transcriber and Tagger"],
             ["API style", "REST/JSON, versioned under /v1, client-generated UUIDs, offline-first sync feed"]],
            [34, 140]), PageBreak()]

# ---- 1 goals
S += [P("1. Goals and scope", H1),
      P("The Android app records short video notes, tags them, and today keeps everything on the phone. The backend adds "
        "durable storage of the videos, a place for later processing (speech-to-text, automatic tags, search) and "
        "synchronisation between installations. This document defines the architecture, the data model, the processing "
        "pipeline, the full REST API, security and a cost model."),
      P("Functional requirements", H2)]
S += bullets([
    "Store each video, its metadata (recorded time, duration, location, tags, note) and derived data (thumbnail, extracted audio, transcript).",
    "Upload large files reliably over mobile networks (resumable, survives app restarts and network loss).",
    "Play videos back on demand without making the buckets public.",
    "Search by tag, date range, place and, later, by what was said (transcript full-text search, then semantic search for questions to an assistant).",
    "Process every video asynchronously: thumbnail, audio extraction, transcript, automatic tags. Failures are retried and visible.",
    "Offline-first: the phone remains the source of truth for creation; the backend is a synchronisation target with a changes feed.",
    "Per-user quotas so that a free tier can be offered and its cost bounded.",
    "Account deletion removes every video, derived file and database row."])
S += [P("Non-goals of the first version", H2)]
S += bullets(["Sharing videos with other users, social features.", "Web client.", "Transcoding to multiple renditions (planned in phase 3).",
              "Payments and billing (only quota fields are prepared)."])

# ---- 2 architecture
S += [P("2. Architecture", H1),
      fig(architecture(), "Figure 1. Components. Solid arrows are synchronous calls, dashed arrows are token checks or calls to external services. "
          "Video bytes never pass through the API service (arrow 3)."),
      P("Components", H2),
      table([["Component", "Responsibility", "Why"],
             ["API service (Cloud Run)", "REST API, token verification, metadata CRUD, issues upload sessions and signed URLs, enqueues processing.",
              "Stateless, scales to zero. Request-based pricing: $0.40 per million requests, 2 million requests, 180,000 vCPU-seconds and 360,000 GiB-seconds per month free."],
             ["Worker service (Cloud Run)", "Receives Cloud Tasks pushes. Runs ffmpeg (thumbnail, audio extraction), calls the AI providers, writes results.",
              "Separate service so that heavy CPU work and long timeouts do not affect API latency. Same codebase, different entry point."],
             ["Cloud Storage", "Originals, thumbnails, extracted audio. Private buckets, one object prefix per user.",
              "Resumable uploads are built in; the session URI is itself the credential (no signing needed for the PUTs). V4 signed URLs for playback (maximum 7 days)."],
             ["Cloud SQL (PostgreSQL)", "All metadata, tags, transcripts, job state, usage counters. Full-text index on transcripts.",
              "Relational model fits tags + filters. One engine for metadata and search keeps the first version simple."],
             ["Identity Platform", "Sign-in (Google account), issues ID tokens (JWT).",
              "Tier 1 providers are free up to 50,000 monthly active users; $0.0055 per user for 50,000-100,000."],
             ["Cloud Tasks", "Reliable, retried delivery of processing jobs to the worker.",
              "First 1,000,000 operations per month free, then $0.40 per million."],
             ["AI providers", "Speech-to-text and tag extraction behind the Transcriber and Tagger interfaces.",
              "Provider is replaceable (cloud API now, self-hosted model later) without changing the data model."]],
            [34, 70, 70]),
      P("Why Google Cloud", H2)]
S += bullets([
    "Every component above exists as a managed service with a free tier that covers a pilot, so the fixed cost at start is essentially the database (smallest Cloud SQL instance, derived $7.67 per month for db-f1-micro, $25.55 for db-g1-small; shared-core instances have no SLA).",
    "Google Cloud was chosen over AWS (decision of 2026-12-22) on price, reliability and service availability: the fixed cost at start is lower, while AWS is cheaper for a database with a standby in a second zone. AI providers are reached over HTTPS from either cloud.",
    "Service-to-service security is built in: Cloud Tasks signs pushes to Cloud Run with an OIDC token, and the worker accepts only that identity.",
    "Main weakness: egress. Cloud Storage internet egress is $0.12 per GiB (first 10 TiB, worldwide excluding Asia and Australia), while Cloudflare R2 charges nothing for egress and $0.0185 per GB-month for storage (new subscriptions). See section 9 for what this means in money. The storage access is isolated in one module so that the object store can be swapped later; R2's S3-compatible multipart upload and presigned URLs were not verified (section 10), therefore it is not the first choice."])

# ---- 3 data model
S += [PageBreak(), P("3. Data model", H1),
      fig(er(), "Figure 2. Main tables (PostgreSQL). Timestamps are UTC. Client-generated UUIDs make creation idempotent."),
      P("Rules", H2)]
S += bullets([
    "<b>videos.id</b> is generated by the phone (UUID v4). A repeated POST with the same id and the same payload returns the existing record (idempotent); a different payload returns 409.",
    "<b>videos.version</b> increases on every change. Updates use If-Match with the version (optimistic concurrency); mismatch returns 412.",
    "<b>Soft delete</b>: deleted_at is set and the record appears in the changes feed as a tombstone. A purge job removes the objects and rows after the retention period (parameter, proposed 30 days).",
    "<b>Object keys</b>: u/{user_id}/v/{video_id}/original.mp4, thumb.jpg, audio.m4a (later rendition-720p.mp4). The user_id prefix makes bulk deletion and per-user accounting a prefix operation.",
    "<b>Location</b>: stored as latitude, longitude, a precision flag and a place name. Default precision is coarse: coordinates rounded to 2 decimal places (about 1.1 km). Exact coordinates only if the user opts in (users.location_precision).",
    "<b>Tags</b> belong to a user (unique name, case-insensitive). video_tags.source is user or auto; automatic tags carry a confidence and never overwrite user tags.",
    "<b>Transcripts</b> hold the plain text, the detected language and a tsvector for full-text search. Timed segments are not stored in the first version, so search finds a video and not a moment in it.",
    "<b>AI consent</b>: users.ai_processing_enabled defaults to false. Nothing is sent to an external AI provider until the user turns it on."])

# ---- 4 flows
S += [PageBreak(), P("4. Flows", H1), P("4.1 Upload and processing", H2),
      fig(sequence(["App", "API", "Cloud Storage", "Cloud Tasks", "Worker"],
                   [(0, 1, "POST /v1/videos (metadata, client UUID)", False),
                    (1, 0, "201 status=created", True),
                    (0, 1, "POST /v1/videos/{id}/upload-session", False),
                    (1, 2, "start resumable session (server credentials)", False),
                    (1, 0, "upload_url (session URI)", True),
                    (0, 2, "PUT chunks directly to upload_url (resume after loss)", False),
                    (0, 1, "POST /v1/videos/{id}/complete (size, crc32c)", False),
                    (1, 2, "read object metadata, compare size/checksum", False),
                    (1, 3, "enqueue process-video", False),
                    (3, 4, "OIDC push /internal/process-video", False),
                    (4, 2, "download, extract thumb + audio, upload derived files", False),
                    (4, 4, "STT, tags, index (if AI enabled); update DB", False)]),
          "Figure 3. Upload and processing. The app talks to Cloud Storage directly for the bytes; the API only creates the session and verifies the result."),
      P("A resumable session URI expires after one week; a request on an expired URI returns 410 or 404. A reconciliation job therefore "
        "moves videos that stay in <i>uploading</i> for 7 days to <i>upload_expired</i>; the app can ask for a new session. "
        "A resumable upload of one object counts as one Class A operation ($0.005 per 1,000 for Standard single-region)."),
      P("4.2 Video status", H2),
      fig(state_machine(), "Figure 4. Video status. Each processing step is a row in processing_jobs with its own attempts and error; the video becomes ready when thumbnail and audio exist, "
          "transcript and tags are filled in later and reported separately (transcript.status)."),
      P("4.3 Playback", H2),
      P("GET /v1/videos/{id}/playback returns a V4 signed URL for the original (default lifetime 15 minutes, maximum allowed by Cloud Storage is 7 days) "
        "and one for the thumbnail. Media3 plays the URL directly; Cloud Storage serves HTTP range requests, so seeking works without server code. "
        "The playback endpoint checks ownership on every call; the URL itself is not tied to the token, so it is short-lived."),
      P("4.4 Synchronisation", H2),
      P("The phone creates records locally and pushes them (4.1). To discover changes made elsewhere (another phone, server-side tags), it polls "
        "GET /v1/changes?since={cursor}. The cursor is the pair (updated_at, id) of the last item seen. Rows that commit out of order with respect to "
        "updated_at can be missed by a single pass, so the client re-reads with an overlap window of 5 minutes and ignores items whose version it already has. "
        "Deletions are returned as tombstones."),
      P("4.5 Account deletion", H2),
      P("DELETE /v1/me returns 202 and creates a deletion job: delete all objects under u/{user_id}/, delete rows, delete the Identity Platform user, "
        "and write an audit line without personal data. The job is retried until it completes.")]

# ---- 5 API conventions
S += [P("5. API reference", H1), P("5.1 Conventions", H2)]
S += bullets([
    "Base path <b>/v1</b>. JSON (UTF-8). Timestamps are RFC 3339 in UTC. Identifiers are UUIDs. Additive changes do not change the version; breaking changes create /v2.",
    "<b>Authentication</b>: Authorization: Bearer &lt;Identity Platform ID token&gt;. The backend verifies signature, issuer, audience and expiry and takes the user id from the token subject. A user can only ever see their own data; other users' ids return 404, not 403.",
    "<b>Errors</b>: application/problem+json (RFC 9457) with type, title, status, detail and a machine-readable code. 400 validation, 401 token missing or invalid, 403 quota or consent missing, 404 not found, 409 conflict, 412 version mismatch, 413 too large, 429 rate limit, 5xx server.",
    "<b>Pagination</b>: limit (default 50, maximum 200) and an opaque cursor; the response carries next_cursor or null.",
    "<b>Idempotency</b>: creation is keyed by the client UUID. Other POST actions are safe to repeat (complete, reprocess).",
    "<b>Concurrency</b>: ETag = version; PATCH and DELETE accept If-Match.",
    "<b>Rate limit</b>: default 120 requests per minute per user (parameter); response headers RateLimit-Limit and Retry-After on 429.",
    "<b>Sizes</b>: maximum video 2 GiB and 10 minutes in the first version (parameters)."])

ep = [["Method and path", "Purpose", "Success", "Notes"],
      ["<b>Account</b>", "", "", ""],
      ["GET /v1/me", "Profile, settings, plan", "200", ""],
      ["PATCH /v1/me", "Change settings: ai_processing_enabled, location_precision, language_hint, auto_tag_limit", "200", "Turning AI on records consent time"],
      ["GET /v1/me/usage", "Storage bytes, AI minutes this month, quotas", "200", "Used by the app to show limits"],
      ["DELETE /v1/me", "Delete account and all data", "202", "Asynchronous, see 4.5"],
      ["<b>Videos</b>", "", "", ""],
      ["POST /v1/videos", "Create record (metadata) with client UUID", "201 / 200", "Idempotent by id; 409 on different payload"],
      ["POST /v1/videos/{id}/upload-session", "Start or restart the resumable upload", "200", "Returns upload_url, expires_at"],
      ["POST /v1/videos/{id}/complete", "Declare the upload finished; server verifies size and checksum", "202", "Enqueues processing; 409 if object missing"],
      ["GET /v1/videos", "List and filter", "200", "Filters in 5.3"],
      ["GET /v1/videos/{id}", "One video with tags and transcript status", "200", ""],
      ["PATCH /v1/videos/{id}", "Change title, note, tags, location", "200", "If-Match required"],
      ["DELETE /v1/videos/{id}", "Soft delete", "204", "Purged after retention period"],
      ["POST /v1/videos/{id}/restore", "Undo soft delete", "200", "Only before purge"],
      ["GET /v1/videos/{id}/playback", "Signed URLs for video and thumbnail", "200", "Short-lived"],
      ["POST /v1/videos/{id}/reprocess", "Run processing steps again", "202", "Counts against AI quota"],
      ["<b>Transcript</b>", "", "", ""],
      ["GET /v1/videos/{id}/transcript", "Transcript text", "200", "status: none, pending, ready, failed, disabled"],
      ["<b>Tags</b>", "", "", ""],
      ["GET /v1/tags", "All tags of the user with counts and colour index", "200", "Powers the tag cloud"],
      ["PATCH /v1/tags/{name}", "Rename a tag", "200", "Merges if the new name exists"],
      ["POST /v1/tags/merge", "Merge several tags into one", "200", "Body: from[], to"],
      ["DELETE /v1/tags/{name}", "Remove the tag from all videos", "204", ""],
      ["<b>Search</b>", "", "", ""],
      ["GET /v1/search", "Full-text over transcripts, title, note and tags", "200", "Returns text snippets"],
      ["POST /v1/search/semantic", "Meaning-based search for assistant questions (phase 3)", "200", "Embeddings; not in first release"],
      ["<b>Sync</b>", "", "", ""],
      ["GET /v1/changes", "Changes feed since a cursor, including tombstones", "200", "See 4.4"],
      ["<b>Operations</b>", "", "", ""],
      ["GET /healthz", "Liveness and database check (no auth)", "200", ""],
      ["POST /internal/process-video", "Cloud Tasks target (worker service only)", "204", "Accepts only the Cloud Tasks OIDC identity"]]
t = table(ep, [52, 66, 16, 40])
t.setStyle(TableStyle([("BACKGROUND", (0, r), (-1, r), colors.HexColor("#dde3f7")) for r in (1, 6, 17, 19, 24, 27, 29)]
                      + [("SPAN", (0, r), (-1, r)) for r in (1, 6, 17, 19, 24, 27, 29)]))
S += [P("5.2 Endpoint overview", H2), t, Spacer(1, 3)]

S += [P("5.3 List filters (GET /v1/videos)", H2),
      table([["Parameter", "Meaning"],
             ["tag (repeatable)", "Video must have all given tags (AND), matching the app's behaviour"],
             ["from, to", "recorded_at range, inclusive, dates or timestamps"],
             ["near=lat,lon&amp;radius_km=", "Within a radius (uses stored coarse coordinates)"],
             ["q", "Same as /v1/search but returns videos only"],
             ["status", "created, uploading, uploaded, processing, ready, failed, upload_expired"],
             ["include_deleted", "true returns tombstones (used by sync)"],
             ["sort", "recorded_at_desc (default), recorded_at_asc"],
             ["limit, cursor", "Pagination"]], [50, 124])]

S += [P("5.4 Representative payloads", H2), P("Create a video (the app already has the file and its metadata):", SMALL),
      code("""
POST /v1/videos
{
  "id": "0b9f6c0e-8f5a-4c1e-9a52-6d1f0c5b7a11",
  "recorded_at": "2026-12-21T08:15:30Z",
  "duration_ms": 61250,
  "size_bytes": 58213004,
  "content_type": "video/mp4",
  "location": {"lat": 38.72, "lon": -9.14, "precision": "coarse", "place_name": "Lisbon, Portugal"},
  "tags": ["work"]
}
201 Created
ETag: "1"
{ "id": "0b9f6c0e-...", "status": "created", "version": 1, ... }
"""), Spacer(1, 3), P("Start the upload and finish it:", SMALL),
      code("""
POST /v1/videos/0b9f6c0e-.../upload-session
200 { "upload_url": "https://storage.googleapis.com/upload/storage/v1/b/<bucket>/o?uploadType=resumable&...",
      "method": "PUT", "expires_at": "2026-12-28T08:16:00Z" }

   (the app PUTs the file to upload_url in chunks; after a failure it queries the persisted offset and resumes)

POST /v1/videos/0b9f6c0e-.../complete
{ "size_bytes": 58213004, "crc32c": "AAAAAA==" }
202 { "id": "0b9f6c0e-...", "status": "uploaded", "version": 2 }
"""), Spacer(1, 3), P("A processed video:", SMALL),
      code("""
GET /v1/videos/0b9f6c0e-...
{
  "id": "0b9f6c0e-8f5a-4c1e-9a52-6d1f0c5b7a11",
  "status": "ready", "version": 4,
  "recorded_at": "2026-12-21T08:15:30Z", "duration_ms": 61250, "size_bytes": 58213004,
  "title": null, "note": null,
  "location": {"lat": 38.72, "lon": -9.14, "precision": "coarse", "place_name": "Lisbon, Portugal"},
  "tags": [ {"name": "work", "source": "user"},
            {"name": "project planning", "source": "auto", "confidence": 0.82} ],
  "transcript": {"status": "ready", "language": "en"},
  "created_at": "2026-12-21T08:16:02Z", "updated_at": "2026-12-21T08:19:40Z"
}
"""), Spacer(1, 3), P("Playback, transcript, search, changes, error:", SMALL),
      code("""
GET /v1/videos/{id}/playback
{ "video_url": "https://storage.googleapis.com/<bucket>/u/.../original.mp4?X-Goog-Signature=...",
  "thumbnail_url": "https://storage.googleapis.com/<bucket>/u/.../thumb.jpg?X-Goog-Signature=...",
  "expires_at": "2026-12-21T08:35:00Z" }

GET /v1/videos/{id}/transcript
{ "status": "ready", "language": "en", "text": "..."
  }

GET /v1/search?q=budget+meeting&from=2026-01-01&tag=work&limit=20
{ "items": [ { "video_id": "0b9f6c0e-...", "score": 0.71,
               "snippets": [ {"text": "... the <b>budget</b> meeting moved ..."} ] } ],
  "next_cursor": null }

GET /v1/changes?since=2026-12-21T08:00:00Z,0b9f6c0e-...&limit=100
{ "items": [ {"type": "video", "id": "0b9f6c0e-...", "op": "upsert", "version": 4},
             {"type": "video", "id": "7c11e1aa-...", "op": "delete", "version": 9} ],
  "next_cursor": "2026-12-21T08:19:40Z,0b9f6c0e-..." }

HTTP/1.1 412 Precondition Failed  (Content-Type: application/problem+json)
{ "type": "https://api.videodiary.example/errors/version-mismatch", "title": "Version mismatch",
  "status": 412, "code": "version_mismatch", "detail": "Current version is 5, request had 4." }
""")]

# ---- 6 processing
S += [P("6. Processing pipeline", H1),
      table([["Step", "What it does", "Runs when", "Output"],
             ["audio", "ffmpeg: extract mono audio track (compact, e.g. 16 kHz), measure duration", "always after upload", "audio.m4a, duration"],
             ["thumb", "ffmpeg: one frame (e.g. at 1 s) as JPEG", "always", "thumb.jpg"],
             ["stt", "Transcriber.transcribe(audio) -> text + detected language (gpt-transcribe)", "ai_processing_enabled and quota left", "transcripts row"],
             ["tags", "Tagger.extract(text, location, existing_tags) -> 3 to 7 tags in the language of the recording, with confidence", "after stt", "video_tags (source=auto)"],
             ["index", "Update full-text index (and, in phase 3, embeddings)", "after stt", "tsv, embeddings"]],
            [14, 88, 40, 32]), Spacer(1, 4)]
S += bullets([
    "Each step is idempotent and recorded in processing_jobs; the worker skips steps that are done. Cloud Tasks retries with backoff; after the maximum attempts the step is marked failed and the video stays usable.",
    "The audio track is extracted on the server so that only audio (not the video) is sent to a speech provider; the video never leaves the user's storage prefix.",
    "<b>Transcriber</b> is implemented with OpenAI gpt-transcribe (input file up to 25 MB; the language is detected, a hint is optional). The <b>Tagger</b> model is chosen by price and language support. Both sit behind interfaces and can be replaced.",
    "Full-text search starts with PostgreSQL tsvector. Support for Ukrainian in a built-in text search configuration was not verified (section 10); the fallback is the language-neutral configuration plus trigram matching.",
    "Semantic search for questions such as 'what did I think about X' needs embeddings of transcript chunks (phase 3). The table and endpoint are reserved, pgvector support on Cloud SQL must be verified first."])

# ---- 7 security
S += [P("7. Security and privacy", H1)]
S += bullets([
    "Buckets are private (uniform bucket-level access, public access prevented). Only the API and worker service accounts can read or write; users reach objects only through short-lived URLs created after an ownership check.",
    "Service accounts follow least privilege: API (object create, read metadata, sign), worker (object read and write under the data bucket, no deletion), purge job (delete only).",
    "The upload session URI is a bearer credential and is returned only to the owner over HTTPS; sessions are bound to the object key chosen by the server.",
    "Tokens are verified on every request. The internal endpoint requires the Cloud Tasks OIDC identity and is not reachable with a user token.",
    "Personal data in logs is avoided: logs contain ids and statuses, not transcripts, titles, notes or coordinates.",
    "Diary content is sensitive. Defaults: AI processing off, coarse location, no analytics on content. Users can export (phase 4) and delete everything.",
    "Data at rest is encrypted by the platform by default; customer-managed keys are not planned. Legal review (GDPR, data location, minors) was not performed and is required before a public launch."])

# ---- 8 operations
S += [P("8. Operations", H1)]
S += bullets([
    "Infrastructure as code (Terraform) for projects, buckets, service accounts, Cloud SQL, queues; one environment for development and one for production.",
    "CI: the existing GitHub Actions pipeline gains backend build, unit and integration tests (Postgres in a container), then deploy to Cloud Run on merge to main. Same pull request and pre-release rules as the app.",
    "Observability: structured logs with request id; alerts on 5xx rate, queue age and failed jobs; a dashboard for storage growth and AI minutes.",
    "Backups: Cloud SQL automated backups with point-in-time recovery; object versioning off (soft delete in the database is the user-facing undo), bucket-level soft delete optional.",
    "Reconciliation jobs (Cloud Scheduler): expire stale uploads (7 days), purge soft-deleted items after retention, recompute usage."])

# ---- 9 costs
S += [P("9. Cost model", H1),
      P("Verified unit prices (vendor pages, 2026-12-21)", H2),
      table([["Item", "Price", "Source page"],
             ["GCS Standard storage, us-central1", "$0.000027397 per GiB-hour (derived $0.0200 per GiB-month)", "cloud.google.com/storage/pricing"],
             ["GCS Nearline / Coldline / Archive", "derived $0.0100 / $0.0040 / $0.0012 per GiB-month; minimum 30 / 90 / 365 days; retrieval $0.01 / $0.02 / $0.05 per GiB", "same"],
             ["GCS operations (Standard, single region)", "Class A $0.005 and Class B $0.0004 per 1,000", "same"],
             ["GCS internet egress", "$0.12 per GiB (first 10 TiB, worldwide excluding Asia and Australia)", "same"],
             ["Cloudflare R2 Standard", "$0.0185 per GB-month (new subscriptions from 2027-01-01; $0.015 until 2027-03-15 for existing pay-as-you-go), egress free", "developers.cloudflare.com/r2/pricing"],
             ["Backblaze B2", "from $6.95 per TB-month; egress free up to 3x stored, then $0.01 per GB", "backblaze.com/cloud-storage/pricing"],
             ["Cloud Run (request-based)", "$0.000024 per vCPU-second, $0.0000025 per GiB-second, $0.40 per million requests", "cloud.google.com/run/pricing"],
             ["Cloud SQL (Iowa)", "db-f1-micro $0.0105/h, db-g1-small $0.035/h; SSD $0.000232877 per GiB-hour (derived $0.17 per GiB-month)", "cloud.google.com/sql/pricing"],
             ["Identity Platform", "free to 50,000 MAU, then $0.0055 per MAU", "cloud.google.com/identity-platform/pricing"],
             ["Cloud Tasks", "1,000,000 operations free, then $0.40 per million", "cloud.google.com/tasks/pricing"]],
            [46, 92, 36]),
      P("Assumptions (mine, not measured)", H2)]
S += bullets([
    "One video of 1 minute per day per user (30 per month). Original size 60 MB per minute (8 Mbit/s); the real bitrate depends on the CameraX quality setting and must be measured on the app.",
    "After 12 months a user holds %.1f GB (%.1f GiB). Per-user storage cost at that point: GCS Standard $%.2f per month, R2 $%.2f per month."
    % (stored_gb_12m, stored_gib_12m, per_user_storage, per_user_r2),
    "Each user streams 2 GiB per month (about 35 minutes of original video); egress then costs $0.24 per user per month on GCS and $0 on R2.",
    "AI cost $%.2f per user per month: gpt-transcribe $0.0045 per minute plus $0.0009 per video for tags (estimate for Gemini 3.5 Flash-Lite; the tag model is not chosen)." % AI_MONTHLY_PER_USER])
S += [P("Result at the end of the first year (steady state of the assumptions)", H2), table(cost_rows, [18, 28, 32, 32, 36, 28]), Spacer(1, 3)]
S += bullets([
    "<b>Video storage is the largest cost</b> after a year: about 2.5 times speech and tag extraction. It also grows every month, while the AI cost per month stays flat.",
    "Levers, in order of effect: (1) record at a lower bitrate in the app (2.5 Mbit/s is 31% of the 8 Mbit/s size); (2) transcode on the server and keep one rendition (phase 3); (3) move videos older than 30 days to Nearline (half the storage price, but a 30-day minimum and $0.01 per GiB retrieval); (4) a free-tier cap on stored GB.",
    "Egress is the second lever. At 2 GiB per user per month it is comparable to storage after a year on GCS; on R2 or behind a CDN with cheaper egress it disappears. Cloud CDN prices were not checked.",
    "Fixed infrastructure at the start: the database ($7.67 to $25.55 per month for the two smallest instances, derived) and nothing else; everything else sits inside free tiers until traffic grows. Database sizing above about 10,000 users was not estimated.",
    "Free tier proposal (parameters, not decided): cap stored data per free user (for example 5 GB, about $0.10 per month on GCS Standard) and AI minutes per month; paid plans raise the caps. The quota fields and /v1/me/usage are in the API from the start so that the limits can be tuned without a client change."])

# ---- 10 open items
S += [P("10. Open decisions and unverified items", H1),
      table([["Item", "Status", "Needed from"],
             ["Region (data location, latency)", "USA decided (2026-12-22), us-central1 proposed; Cloud Run Tier 1 pricing applies to us-central1 and europe-west1; the europe-west1 Cloud Storage price was not confirmed on the page", "Confirm the region"],
             ["Original video bitrate", "Assumed 8 Mbit/s", "Measure CameraX output in the app"],
             ["Cloudflare R2 compatibility", "S3 multipart and presigned URL support not verified; AWS S3 prices not obtained (page did not render)", "Verify if egress cost becomes decisive"],
             ["Cloud CDN price and effect on egress", "Not checked", "Verify"],
             ["pgvector on Cloud SQL; Ukrainian text-search configuration", "Not verified", "Verify before phase 2 and 3"],
             ["GCS resumable chunk size rule (multiples of 256 KiB)", "Not read on the docs in this session", "Verify before writing the Android uploader"],
             ["Tag model; transcription quality on real recordings", "gpt-transcribe chosen; its supported languages are not listed in the guide", "Test on recordings"],
             ["Cloud SQL above db-f1-micro and db-g1-small", "Not priced; shared-core instances have no SLA", "Size when load is known"],
             ["Legal (GDPR, retention, data processing agreements)", "Not assessed", "Before public launch"]],
            [52, 76, 46]),
      P("11. Implementation phases", H1),
      table([["Phase", "Content", "Done when"],
             ["0 Foundation", "GCP projects, Terraform, CI deploy, Cloud SQL, buckets, service accounts, auth verification, /healthz", "Authenticated GET /v1/me works in production"],
             ["1 Core", "Videos CRUD, upload session and complete, playback URLs, tags, changes feed; app uploads in the background and syncs", "A video recorded on the phone appears on a second phone"],
             ["2 Processing", "Task queue, worker, thumbnail and audio, Transcriber and Tagger, transcript endpoint, full-text search, consent switch and quotas", "A new video gets a transcript and auto tags; search finds spoken words"],
             ["3 Scale and intelligence", "Server rendition and bitrate policy, tier to Nearline, embeddings and semantic search endpoint, assistant access", "Question 'what did I think about X' returns relevant moments"],
             ["4 Data rights", "Export, account deletion hardening, audit, privacy documentation", "Deletion verified end to end"]],
            [30, 98, 46])]

# ---- 12 accounts, plans, subscriptions
S += [PageBreak(), P("12. Accounts, plans and subscriptions (first version of our own module)", H1),
      P("Decision of 2026-12-22: user management and subscriptions are our own module, built behind adapters so that a "
        "third-party service can replace parts of it with limited change. Sales channels are the Google Play marketplace "
        "and, later, the Apple marketplace. A web funnel is still an open question. The first region is in the USA "
        "(us-central1 proposed). An iPhone app follows the Android app."),
      P("12.1 Boundaries", H2),
      table([["Adapter", "Responsibility", "First implementation", "Possible replacement"],
             ["IdentityProvider", "Verify a sign-in token; return provider, subject, email. Delete the provider account.",
              "Identity Platform (Google; Apple for iPhone). Assumption: sign-in itself is not written by us.", "Another identity service"],
             ["MarketplaceGateway (one per marketplace)", "Fetch the current state of a purchase; acknowledge it; parse notifications.",
              "Google Play Developer API (purchases.subscriptionsv2) and real-time developer notifications; later the App Store Server API and notifications", "A subscription service"],
             ["SubscriptionService", "Answers: which plan does this account have, until when.", "Our database", "A subscription service"]],
            [34, 50, 56, 34]),
      P("The rest of the server calls only <b>Entitlements</b>: check(account, feature) and consume(account, feature, amount). "
        "It never calls a marketplace or an identity provider directly."),
      P("12.2 Tables", H2),
      table([["Table", "Main columns"],
             ["accounts", "id, region, status (active, blocked, deletion_pending), created_at"],
             ["identities", "account_id, provider, subject (unique with provider), email"],
             ["plans", "id, code, name, rank, is_default"],
             ["plan_versions", "id, plan_id, version, status (draft, published, retired), published_at"],
             ["features", "key, type (switch, limit), unit (bytes, seconds), period (none, month)"],
             ["plan_features", "plan_version_id, feature_key, value"],
             ["plan_products", "plan_version_id, marketplace, product_id, base_plan_id (price and currency live in the marketplace)"],
             ["subscriptions", "id, account_id, plan_version_id, marketplace, purchase_token (unique), status, period_start, period_end, auto_renew, updated_at"],
             ["marketplace_events", "marketplace, event_id (unique), received_at, payload, processed_at, error"],
             ["usage_counters", "account_id, feature_key, period_start, used"],
             ["entitlement_overrides", "account_id, feature_key, value, until, granted_by, reason"],
             ["audit_log", "at, actor, action, object, before, after"]],
            [38, 136]),
      P("usage_counters replaces usage_monthly, and accounts replaces the identity part of users (section 3).", SMALL),
      P("12.3 Subscription status", H2),
      table([["Status", "Paid features", "Meaning"],
             ["pending", "no", "Payment not completed"],
             ["active", "yes", "Paid period, renewing"],
             ["grace", "yes", "Renewal failed, grace period"],
             ["on_hold", "no", "Renewal failed, account hold"],
             ["paused", "no", "Paused by the user"],
             ["canceled", "yes, until period_end", "Will not renew"],
             ["expired", "no", "Ended"],
             ["revoked", "no", "Refunded or withdrawn"]], [30, 40, 104]),
      P("12.4 Rules", H2)]
S += bullets([
    "<b>Effective entitlement</b> = override, else the highest-ranked plan among subscriptions that give paid features, else the default (free) plan.",
    "<b>Purchase</b>: the app attaches an opaque account identifier (obfuscatedAccountId), buys, and sends the purchase token to the server. The server asks the marketplace for the state, stores it and acknowledges the purchase. Google refunds a purchase that is not acknowledged within three days.",
    "<b>Notifications</b> only say that something changed. The server stores the event once (by event_id), then reads the full state from the marketplace. A scheduled job re-reads subscriptions near period_end, so a lost notification is corrected.",
    "A purchase token belongs to one account. A token replaced by an upgrade or re-purchase (linkedPurchaseToken) ends the old record.",
    "<b>Limits</b> are consumed atomically in the database before the work starts and returned if the work fails.",
    "A published plan version is never edited; a change creates a new version, so existing subscribers keep their terms.",
    "Deleting an account removes identities and personal data. It does not cancel a marketplace subscription: the app must tell the user to cancel it in the marketplace."])
S += [P("12.5 API additions", H2),
      table([["Method and path", "Purpose"],
             ["GET /v1/plans", "Published plans, features and product ids"],
             ["GET /v1/me/entitlements", "Effective features, limits, usage and period"],
             ["POST /v1/me/purchases", "Register a purchase token (idempotent)"],
             ["POST /internal/marketplace/google", "Notification push from Pub/Sub, authenticated"],
             ["POST /internal/marketplace/apple", "Apple server notification (later)"],
             ["/admin/v1/...", "Plans, overrides, account lookup; separate authentication; every change in audit_log"]], [62, 112]),
      P("12.6 Open questions", H2)]
S += bullets([
    "Website funnel in addition to the marketplaces.",
    "Contents of the Free and paid plans, prices, trial period.",
    "Whether sign-in itself should also be our own (assumed: no).",
    "Database with a standby, and with it Google Cloud or AWS (decision log D-012).",
    "Admin interface: API only at first, or a web page."])

# ---- appendices: status and decision log, taken from the Markdown files
def markdown(name):
    import re
    text = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", name), encoding="utf-8").read()
    fmt = lambda t: re.sub(r"`([^`]*)`", r'<font face="Courier">\1</font>', esc(t))
    out, para, rows = [], [], []

    def flush():
        if para:
            first = para[0]
            joined = " ".join(x.strip() for x in para)
            out.append(Paragraph(fmt(joined[2:] if first.startswith("- ") else joined), BUL if first.startswith("- ") else BODY,
                                 bulletText="-" if first.startswith("- ") else None))
            para.clear()
        if rows:
            n = len(rows[0])
            widths = [8, 62, 104] if n == 3 else [174 / n] * n
            out.append(table([[fmt(c) for c in r] for r in rows], widths))
            rows.clear()

    for line in text.split("\n"):
        if line.startswith("|"):
            if para:
                flush()
            if not set(line) <= set("|-: "):
                rows.append([c.strip() for c in line.strip("|").split("|")])
        elif line.startswith("#"):
            flush()
            out.append(P(fmt(line.lstrip("# ")), H1 if line.startswith("# ") else H2))
        elif not line.strip():
            flush()
        elif line.startswith("- ") or line[:2].rstrip(".").isdigit():
            flush()
            para.append(line)
        else:
            if rows:
                flush()
            para.append(line)
    flush()
    return out


S += [PageBreak()] + markdown("status-and-next-steps.md") + [PageBreak()] + markdown("decision-log.md")

doc.build(S)
print("wrote", os.path.abspath(OUT))
