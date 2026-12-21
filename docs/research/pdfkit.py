"""Small shared helpers for the research PDFs (reportlab 4.x)."""
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.platypus import (BaseDocTemplate, Frame, PageBreak, PageTemplate, Paragraph, Preformatted,
                                Spacer, Table, TableStyle)

ss = getSampleStyleSheet()
NAVY = colors.HexColor("#1f2a5a")
LIGHT = colors.HexColor("#eef1fb")
GRID = colors.HexColor("#b9c0dc")
BODY = ParagraphStyle("body", parent=ss["Normal"], fontName="Helvetica", fontSize=9.2, leading=12.6, spaceAfter=4)
CELL = ParagraphStyle("cell", parent=BODY, fontSize=7.8, leading=9.8, spaceAfter=0)
CELLB = ParagraphStyle("cellb", parent=CELL, fontName="Helvetica-Bold")
H1 = ParagraphStyle("h1", parent=ss["Heading1"], fontName="Helvetica-Bold", fontSize=15, leading=19, spaceBefore=6,
                    spaceAfter=6, textColor=NAVY, keepWithNext=1)
H2 = ParagraphStyle("h2", parent=ss["Heading2"], fontName="Helvetica-Bold", fontSize=11.2, leading=14, spaceBefore=8,
                    spaceAfter=3, textColor=NAVY, keepWithNext=1)
TITLE = ParagraphStyle("title", parent=H1, fontSize=24, leading=29, spaceAfter=8)
SUB = ParagraphStyle("sub", parent=BODY, fontSize=12, leading=16, textColor=colors.HexColor("#444444"))
CODE = ParagraphStyle("code", fontName="Courier", fontSize=7.3, leading=8.8)
BUL = ParagraphStyle("bul", parent=BODY, leftIndent=12, bulletIndent=2, spaceAfter=2)


def esc(t):
    return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def P(t, st=BODY):
    return Paragraph(t, st)


def bullets(items):
    return [Paragraph(i, BUL, bulletText="-") for i in items]


def code(t, width=174):
    box = Table([[Preformatted(t.strip("\n"), CODE)]], colWidths=[width * mm])
    box.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), colors.HexColor("#f5f6fa")),
                             ("BOX", (0, 0), (-1, -1), 0.4, GRID), ("LEFTPADDING", (0, 0), (-1, -1), 6),
                             ("TOPPADDING", (0, 0), (-1, -1), 4), ("BOTTOMPADDING", (0, 0), (-1, -1), 4)]))
    return box


def table(rows, widths, head=True):
    data = [[Paragraph(c, CELLB if (head and r == 0) else CELL) if isinstance(c, str) else c for c in row]
            for r, row in enumerate(rows)]
    t = Table(data, colWidths=[w * mm for w in widths], repeatRows=1 if head else 0)
    st = [("GRID", (0, 0), (-1, -1), 0.3, GRID), ("VALIGN", (0, 0), (-1, -1), "TOP"),
          ("LEFTPADDING", (0, 0), (-1, -1), 3), ("RIGHTPADDING", (0, 0), (-1, -1), 3),
          ("TOPPADDING", (0, 0), (-1, -1), 2.5), ("BOTTOMPADDING", (0, 0), (-1, -1), 2.5)]
    if head:
        st.append(("BACKGROUND", (0, 0), (-1, 0), LIGHT))
    for i in range(2 if head else 1, len(rows), 2):
        st.append(("BACKGROUND", (0, i), (-1, i), colors.HexColor("#fafbfe")))
    t.setStyle(TableStyle(st))
    return t


def build(path, title, footer_text, story):
    def footer(canv, doc):
        canv.saveState()
        canv.setFont("Helvetica", 7.5)
        canv.setFillColor(colors.HexColor("#666666"))
        canv.drawString(18 * mm, 10 * mm, footer_text)
        canv.drawRightString(A4[0] - 18 * mm, 10 * mm, "Page %d" % doc.page)
        canv.restoreState()

    doc = BaseDocTemplate(path, pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm, topMargin=16 * mm,
                          bottomMargin=17 * mm, title=title, author="Video Diary project")
    doc.addPageTemplates([PageTemplate(id="p", frames=[Frame(doc.leftMargin, doc.bottomMargin, doc.width, doc.height,
                                                            leftPadding=0, rightPadding=0, topPadding=0,
                                                            bottomPadding=0)], onPage=footer)])
    doc.build(story)
