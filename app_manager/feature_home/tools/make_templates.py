#!/usr/bin/env python3
"""Makes the templates of the first screen, in English and Spanish, with a picture of each.

    make_templates.py <folder for the assets>

Needs python-docx, openpyxl, python-pptx and, for the pictures, LibreOffice, pdftoppm and Pillow.
The texts of both languages are side by side: t("English", "Español").
"""
import datetime
import os
import subprocess
import sys
import tempfile

import docx
import openpyxl
import pptx
from docx.enum.table import WD_ALIGN_VERTICAL, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor
from openpyxl.chart import BarChart, DoughnutChart, LineChart, Reference
from openpyxl.formatting.rule import CellIsRule, DataBarRule, FormulaRule
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter
from openpyxl.worksheet.datavalidation import DataValidation
from pptx.chart.data import CategoryChartData
from pptx.enum.chart import XL_CHART_TYPE, XL_LEGEND_POSITION
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Emu, Inches
from pptx.util import Pt as SlidePt

LANGUAGES = ("en", "es")
language = "en"

INK, MUTED = "1F2937", "6B7280"
BLUE, GREEN, ORANGE, TEAL, PURPLE, RED = "1D5FBF", "0B7A4B", "B4500B", "0F766E", "6D3FC0", "B3193B"


def t(english, spanish):
    return english if language == "en" else spanish


# --------------------------------------------------------------------------------------------
# Documents

class Document:
    def __init__(self, accent, margin=2.3, size=11):
        self.accent = accent
        self.doc = docx.Document()
        section = self.doc.sections[0]
        # Letter in America, which both languages here are mostly for
        section.page_width, section.page_height = Cm(21.59), Cm(27.94)
        section.left_margin = section.right_margin = Cm(margin)
        section.top_margin = section.bottom_margin = Cm(margin)
        self.width = 21.59 - 2 * margin
        self.styles(size)
        self.doc.core_properties.author = ""
        self.doc.core_properties.comments = ""

    def styles(self, size):
        styles = self.doc.styles
        normal = styles["Normal"]
        self.font(normal, size, INK)
        normal.paragraph_format.space_after = Pt(6)
        normal.paragraph_format.line_spacing = 1.15
        for name, points, color, before, after in (
            ("Title", 28, self.accent, 0, 4), ("Subtitle", 14, MUTED, 0, 18),
            ("Heading 1", 17, self.accent, 18, 6), ("Heading 2", 13, INK, 12, 4), ("Heading 3", 11, self.accent, 10, 2),
        ):
            style = styles[name]
            self.font(style, points, color, bold=name != "Subtitle")
            style.paragraph_format.space_before = Pt(before)
            style.paragraph_format.space_after = Pt(after)
            border = style.element.find(".//" + qn("w:pBdr"))
            if border is not None:
                border.getparent().remove(border)
        styles["Subtitle"].font.italic = False
        language_tag = OxmlElement("w:lang")
        language_tag.set(qn("w:val"), t("en-US", "es-CO"))
        old = normal.element.rPr.find(qn("w:lang"))
        if old is not None:
            normal.element.rPr.remove(old)
        normal.element.rPr.append(language_tag)

    @staticmethod
    def font(style, points, color, bold=None):
        style.font.name = "Calibri"
        fonts = style.element.get_or_add_rPr().get_or_add_rFonts()
        for attribute in list(fonts.attrib):
            if attribute.endswith("Theme"):
                del fonts.attrib[attribute]
        for script in ("w:ascii", "w:hAnsi", "w:cs", "w:eastAsia"):
            fonts.set(qn(script), "Calibri")
        style.font.size = Pt(points)
        style.font.color.rgb = RGBColor.from_string(color)
        if bold is not None:
            style.font.bold = bold

    def text(self, text="", style=None, align=None, bold=False, color=None, size=None, after=None, before=None, where=None, italic=False):
        paragraph = (where or self.doc).add_paragraph(style=style)
        # **bold** parts
        for i, part in enumerate(text.split("**")):
            if part:
                run = paragraph.add_run(part)
                run.bold = True if bold or i % 2 else None
                run.italic = italic or None
                if color:
                    run.font.color.rgb = RGBColor.from_string(color)
                if size:
                    run.font.size = Pt(size)
        if align:
            paragraph.alignment = {"center": WD_ALIGN_PARAGRAPH.CENTER, "right": WD_ALIGN_PARAGRAPH.RIGHT, "justify": WD_ALIGN_PARAGRAPH.JUSTIFY}[align]
        if after is not None:
            paragraph.paragraph_format.space_after = Pt(after)
        if before is not None:
            paragraph.paragraph_format.space_before = Pt(before)
        return paragraph

    def heading(self, text, level=1, where=None):
        return self.text(text, f"Heading {level}", where=where)

    def bullets(self, items, where=None, numbered=False):
        for item in items:
            self.text(item, "List Number" if numbered else "List Bullet", after=2, where=where)

    def page_break(self):
        self.doc.add_paragraph().add_run().add_break(WD_BREAK.PAGE)

    @staticmethod
    def shade(cell, color):
        shade = OxmlElement("w:shd")
        shade.set(qn("w:val"), "clear")
        shade.set(qn("w:color"), "auto")
        shade.set(qn("w:fill"), color)
        cell._tc.get_or_add_tcPr().append(shade)

    @staticmethod
    def borders(table, color="D1D5DB", inside=True, sides=True):
        borders = OxmlElement("w:tblBorders")
        for side in ("top", "left", "bottom", "right", "insideH", "insideV"):
            line = OxmlElement(f"w:{side}")
            shown = side in ("top", "bottom") or side == "insideH" and inside or side in ("left", "right", "insideV") and sides
            line.set(qn("w:val"), "single" if shown else "nil")
            line.set(qn("w:sz"), "4")
            line.set(qn("w:color"), color)
            borders.append(line)
        table._tbl.tblPr.append(borders)

    def table(self, rows, widths, header=True, sides=False, align=None, where=None, size=10.5):
        table = (where or self.doc).add_table(rows=len(rows), cols=len(widths))
        table.alignment = WD_TABLE_ALIGNMENT.CENTER
        table.autofit = False
        self.borders(table, sides=sides)
        for column, width in zip(table.columns, widths):
            column.width = Cm(width)
        for r, row in enumerate(rows):
            for c, value in enumerate(row):
                cell = table.cell(r, c)
                cell.width = Cm(widths[c])
                cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
                paragraph = cell.paragraphs[0]
                paragraph.paragraph_format.space_before = paragraph.paragraph_format.space_after = Pt(3)
                for i, part in enumerate(str(value).split("**")):
                    run = paragraph.add_run(part)
                    run.font.size = Pt(size)
                    run.bold = True if i % 2 or header and r == 0 else None
                    if header and r == 0:
                        run.font.color.rgb = RGBColor(255, 255, 255)
                if align and align[c] == "r":
                    paragraph.alignment = WD_ALIGN_PARAGRAPH.RIGHT
                if header and r == 0:
                    self.shade(cell, self.accent)
            if header and r == 0:
                repeated = OxmlElement("w:tblHeader")
                table.rows[0]._tr.get_or_add_trPr().append(repeated)
        (where or self.doc).add_paragraph().paragraph_format.space_after = Pt(4)
        return table

    def columns(self, widths):
        """A table without lines, to put things side by side."""
        table = self.doc.add_table(rows=1, cols=len(widths))
        table.autofit = False
        table.alignment = WD_TABLE_ALIGNMENT.CENTER
        for column, cell, width in zip(table.columns, table.rows[0].cells, widths):
            column.width = cell.width = Cm(width)
        return table.rows[0].cells

    @staticmethod
    def filled(cell):
        first = cell.paragraphs[0]
        if not first.text and len(cell.paragraphs) > 1:
            first._p.getparent().remove(first._p)

    def rule(self, color=None, where=None, after=8):
        paragraph = (where or self.doc).add_paragraph()
        paragraph.paragraph_format.space_after = Pt(after)
        paragraph.paragraph_format.space_before = Pt(0)
        paragraph.paragraph_format.line_spacing = Pt(4)
        border = OxmlElement("w:pBdr")
        line = OxmlElement("w:bottom")
        for name, value in (("val", "single"), ("sz", "12"), ("space", "1"), ("color", color or self.accent)):
            line.set(qn(f"w:{name}"), value)
        border.append(line)
        paragraph._p.get_or_add_pPr().append(border)

    def page_numbers(self, text=""):
        paragraph = self.doc.sections[0].footer.paragraphs[0]
        paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
        run = paragraph.add_run(text + ("  ·  " if text else ""))
        run.font.size = Pt(9)
        run.font.color.rgb = RGBColor.from_string(MUTED)
        run = paragraph.add_run()
        run.font.size = Pt(9)
        run.font.color.rgb = RGBColor.from_string(MUTED)
        for kind, instruction in (("begin", None), (None, "PAGE"), ("end", None)):
            if kind:
                part = OxmlElement("w:fldChar")
                part.set(qn("w:fldCharType"), kind)
            else:
                part = OxmlElement("w:instrText")
                part.text = instruction
            run._r.append(part)

    def save(self, path):
        self.doc.save(path)


def letter(path):
    d = Document(BLUE, margin=2.5)
    d.text(t("Your name", "Tu nombre"), "Title", after=0)
    d.text(t("Your profession  ·  City  ·  Phone  ·  Email", "Tu profesión  ·  Ciudad  ·  Teléfono  ·  Correo"), color=MUTED, after=2)
    d.rule(after=18)
    d.text(t("City, day month year", "Ciudad, día de mes de año"), after=18)
    d.text(t("**Mr./Ms. Name Surname**", "**Señor(a) Nombre Apellido**"), after=0)
    d.text(t("Position", "Cargo"), after=0)
    d.text(t("Company or institution", "Empresa o institución"), after=0)
    d.text(t("City", "Ciudad"), after=18)
    d.text(t("**Subject:** what the letter is about, in one line", "**Asunto:** de qué trata la carta, en una línea"), after=14)
    d.text(t("Dear Mr./Ms. Surname:", "Cordial saludo:"), after=10)
    d.text(t("Say in the first sentence why you write and what you ask for. Whoever reads it should know from here what you need.",
             "Di en la primera frase por qué escribes y qué solicitas. Quien la lea debe saber desde aquí qué necesitas."), align="justify", after=10)
    d.text(t("Explain the reasons in this paragraph, with the dates, places and figures that matter. If you enclose documents, name them here.",
             "Explica las razones en este párrafo, con las fechas, lugares y cifras que importan. Si adjuntas documentos, nómbralos aquí."), align="justify", after=10)
    d.text(t("Close with what you expect to happen next and how to reach you.", "Cierra con lo que esperas que pase después y cómo te pueden contactar."), align="justify", after=10)
    d.text(t("Thank you for your attention.", "Agradezco tu atención."), after=16)
    d.text(t("Sincerely,", "Atentamente,"), after=48)
    d.text("______________________________", color=MUTED, after=0)
    d.text(t("**Your name**", "**Tu nombre**"), after=0)
    d.text(t("ID and phone", "Documento y teléfono"), color=MUTED)
    d.save(path)


def resume(path):
    d = Document(TEAL, margin=1.8, size=10.5)
    d.text(t("Name Surname", "Nombre Apellido"), "Title", after=0)
    d.text(t("The profession or position you look for", "La profesión o el cargo que buscas"), "Subtitle", after=4)
    d.rule(after=6)
    side, main = d.columns((5.8, 12.0))

    def part(cell, title):
        d.text(title, bold=True, color=TEAL, size=12.5, before=10, after=3, where=cell)

    part(side, t("Contact", "Contacto"))
    for line in (t("Phone", "Teléfono"), t("Email", "Correo"), t("City, country", "Ciudad, país"), "linkedin.com/in/…"):
        d.text(line, where=side, after=1)
    part(side, t("Skills", "Habilidades"))
    d.bullets(t(["A tool you master", "A method you know", "Another skill of the job"], ["Una herramienta que dominas", "Un método que conoces", "Otra habilidad del cargo"]), where=side)
    part(side, t("Languages", "Idiomas"))
    d.text(t("Spanish: native", "Español: nativo"), where=side, after=1)
    d.text(t("English: B2", "Inglés: B2"), where=side, after=1)
    part(side, t("Certificates", "Certificados"))
    d.bullets(t(["Course, institution (year)", "Course, institution (year)"], ["Curso, institución (año)", "Curso, institución (año)"]), where=side)

    part(main, t("Profile", "Perfil"))
    d.text(t("Two or three lines: what you do, for how long, and the result you are proudest of. Write it for the offer you apply to.",
             "Dos o tres líneas: qué haces, desde hace cuánto, y el resultado del que más te enorgulleces. Escríbelo para la oferta a la que aplicas."), where=main)
    part(main, t("Experience", "Experiencia"))
    for _ in range(2):
        d.text(t("**Position**, Company", "**Cargo**, Empresa"), where=main, after=0)
        d.text(t("Month year – Month year  ·  City", "Mes año – Mes año  ·  Ciudad"), color=MUTED, size=9.5, where=main, after=2)
        d.bullets(t(["What you achieved, with a figure: “I cut the maintenance time by 20 %”.", "What you were in charge of."],
                    ["Qué lograste, con una cifra: “Reduje el tiempo de mantenimiento un 20 %”.", "De qué estabas a cargo."]), where=main)
    part(main, t("Education", "Formación"))
    d.text(t("**Degree**, Institution", "**Título**, Institución"), where=main, after=0)
    d.text(t("Year – Year  ·  City", "Año – Año  ·  Ciudad"), color=MUTED, size=9.5, where=main)
    part(main, t("Projects", "Proyectos"))
    d.text(t("**Name of the project.** What it solves and what you did in it, in two lines.", "**Nombre del proyecto.** Qué resuelve y qué hiciste en él, en dos líneas."), where=main)
    part(main, t("References", "Referencias"))
    d.text(t("Name, position, company, phone.", "Nombre, cargo, empresa, teléfono."), where=main)
    d.filled(side)
    d.filled(main)
    d.save(path)


def report(path):
    d = Document(BLUE)
    d.text(before=150)
    d.text(t("Title of the report", "Título del informe"), "Title", after=6)
    d.text(t("A line that says what it is about", "Una línea que diga de qué trata"), "Subtitle", after=10)
    d.rule(after=200)
    d.text(t("**Prepared by:** Name Surname", "**Elaborado por:** Nombre Apellido"), after=2)
    d.text(t("**For:** Company or person", "**Para:** Empresa o persona"), after=2)
    d.text(t("**Date:** day month year", "**Fecha:** día de mes de año"), after=2)
    d.page_break()
    d.heading(t("Summary", "Resumen"))
    d.text(t("The whole report in five lines: the question, how it was answered, what was found and what is recommended. Many only read this page.",
             "Todo el informe en cinco líneas: la pregunta, cómo se respondió, qué se encontró y qué se recomienda. Muchas personas solo leen esta página."), align="justify")
    d.heading(t("Background", "Antecedentes"))
    d.text(t("What was happening, and why this report was asked for.", "Qué estaba pasando y por qué se pidió este informe."), align="justify")
    d.heading(t("Method", "Metodología"))
    d.bullets(t(["Which data was used, and from when.", "How it was measured or calculated.", "What was left out, and why."],
                ["Qué datos se usaron y de qué fechas.", "Cómo se midió o se calculó.", "Qué quedó por fuera y por qué."]))
    d.heading(t("Results", "Resultados"))
    d.text(t("Table 1. A name for the table", "Tabla 1. Un nombre para la tabla"), bold=True, size=10, after=4)
    d.table([[t("Item", "Concepto"), t("Before", "Antes"), t("After", "Después"), t("Change", "Cambio")],
             [t("First indicator", "Primer indicador"), "120", "96", "−20 %"],
             [t("Second indicator", "Segundo indicador"), "45", "61", "+36 %"],
             [t("Third indicator", "Tercer indicador"), "8,2" if language == "es" else "8.2", "8,9" if language == "es" else "8.9", "+9 %"]],
            (7.5, 3.1, 3.1, 3.1), align="lrrr")
    d.heading(t("What the figures say", "Lo que dicen las cifras"), 2)
    d.text(t("Explain the table in words: which change matters most, and what caused it.", "Explica la tabla en palabras: qué cambio importa más y qué lo causó."), align="justify")
    d.heading(t("Conclusions", "Conclusiones"))
    d.bullets(t(["The first conclusion answers the question of the beginning.", "The second one tells what isn't known yet."],
                ["La primera conclusión responde la pregunta del comienzo.", "La segunda dice qué no se sabe todavía."]), numbered=True)
    d.heading(t("Recommendations", "Recomendaciones"))
    d.table([[t("What to do", "Qué hacer"), t("Who", "Quién"), t("By when", "Para cuándo")],
             [t("First step", "Primer paso"), t("Name", "Nombre"), t("Date", "Fecha")], [t("Second step", "Segundo paso"), t("Name", "Nombre"), t("Date", "Fecha")]], (9.4, 4, 3.4))
    d.page_numbers(t("Title of the report", "Título del informe"))
    d.save(path)


def minutes(path):
    d = Document(PURPLE)
    d.text(t("Meeting minutes", "Acta de reunión"), "Title", after=2)
    d.text(t("Name of the team or project", "Nombre del equipo o proyecto"), "Subtitle", after=8)
    table = d.table([[t("**Minutes no.**", "**Acta n.º**"), "001", t("**Date**", "**Fecha**"), t("day/month/year", "día/mes/año")],
                     [t("**Place**", "**Lugar**"), t("Room or link", "Sala o enlace"), t("**Time**", "**Hora**"), "9:00 – 10:00"],
                     [t("**Led by**", "**Dirige**"), t("Name", "Nombre"), t("**Notes by**", "**Toma nota**"), t("Name", "Nombre")]], (3.2, 5.3, 3.2, 5.3), header=False, sides=True)
    for row in table.rows:
        for c in (0, 2):
            d.shade(row.cells[c], "F1ECFB")
    d.heading(t("Who came", "Asistentes"))
    d.table([[t("Name", "Nombre"), t("Position", "Cargo"), t("Came", "Asistió")], [t("Name Surname", "Nombre Apellido"), t("Position", "Cargo"), "✓"],
             [t("Name Surname", "Nombre Apellido"), t("Position", "Cargo"), "✓"], [t("Name Surname", "Nombre Apellido"), t("Position", "Cargo"), ""]], (7, 7, 3))
    d.heading(t("Points", "Orden del día"))
    d.bullets(t(["What was left pending in the last meeting", "First subject", "Second subject", "Other matters"],
                ["Pendientes de la reunión anterior", "Primer tema", "Segundo tema", "Varios"]), numbered=True)
    d.heading(t("What was said", "Desarrollo"))
    d.heading(t("First subject", "Primer tema"), 3)
    d.text(t("What was discussed, in two or three lines, and **what was decided**.", "Lo que se habló, en dos o tres líneas, y **lo que se decidió**."))
    d.heading(t("Second subject", "Segundo tema"), 3)
    d.text(t("What was discussed, in two or three lines, and **what was decided**.", "Lo que se habló, en dos o tres líneas, y **lo que se decidió**."))
    d.heading(t("Commitments", "Compromisos"))
    d.table([[t("What", "Qué"), t("Who", "Responsable"), t("For when", "Fecha"), t("State", "Estado")],
             [t("Send the quote", "Enviar la cotización"), t("Name", "Nombre"), t("Date", "Fecha"), t("Pending", "Pendiente")],
             [t("Review the plans", "Revisar los planos"), t("Name", "Nombre"), t("Date", "Fecha"), t("Pending", "Pendiente")]], (7, 4, 3, 3))
    d.text(t("**Next meeting:** day, time and place", "**Próxima reunión:** día, hora y lugar"), before=4, after=36)
    left, right = d.columns((8.5, 8.5))
    for cell, who in ((left, t("Led by", "Dirige")), (right, t("Notes by", "Toma nota"))):
        d.text("__________________________", color=MUTED, after=0, where=cell)
        d.text(who, where=cell)
        d.filled(cell)
    d.page_numbers()
    d.save(path)


def proposal(path):
    d = Document(ORANGE)
    d.text(t("Proposal", "Propuesta comercial"), "Title", after=2)
    d.text(t("What you offer, for whom", "Lo que ofreces, para quién"), "Subtitle", after=8)
    d.rule(after=10)
    left, right = d.columns((9, 8))
    d.text(t("**For:** Client's name", "**Para:** Nombre del cliente"), where=left, after=1)
    d.text(t("Company  ·  City", "Empresa  ·  Ciudad"), where=left, after=1, color=MUTED)
    d.text(t("**No.:** 2027-001", "**N.º:** 2027-001"), where=right, after=1, align="right")
    d.text(t("**Valid until:** date", "**Válida hasta:** fecha"), where=right, after=1, align="right")
    d.filled(left)
    d.filled(right)
    d.heading(t("What you need", "Lo que necesitas"))
    d.text(t("The client's problem, in their own words. It shows that you understood it.", "El problema del cliente, en sus palabras. Demuestra que lo entendiste."), align="justify")
    d.heading(t("What we propose", "Lo que proponemos"))
    d.bullets(t(["What is delivered, one item per line.", "What it solves.", "What isn't included, to avoid misunderstandings."],
                ["Qué se entrega, un punto por línea.", "Qué resuelve.", "Qué no incluye, para evitar malentendidos."]))
    d.heading(t("Investment", "Inversión"))
    money = (lambda n: f"$ {n:,}".replace(",", ".")) if language == "es" else (lambda n: f"$ {n:,}")
    scale = 1 if language == "es" else 0
    prices = (1200000, 850000, 300000) if scale else (1200, 850, 300)
    d.table([[t("Item", "Concepto"), t("Qty.", "Cant."), t("Price", "Valor unitario"), "Total"],
             [t("Design and studies", "Diseño y estudios"), "1", money(prices[0]), money(prices[0])],
             [t("Installation", "Instalación"), "2", money(prices[1]), money(2 * prices[1])],
             [t("Training", "Capacitación"), "1", money(prices[2]), money(prices[2])],
             ["", "", "**Total**", f"**{money(prices[0] + 2 * prices[1] + prices[2])}**"]], (7.4, 1.8, 3.9, 3.9), align="lrrr")
    d.heading(t("Time and conditions", "Tiempos y condiciones"))
    d.table([[t("Stage", "Etapa"), t("Time", "Duración"), t("Payment", "Pago")], [t("Start", "Inicio"), t("Week 1", "Semana 1"), "50 %"],
             [t("Delivery", "Entrega"), t("Week 4", "Semana 4"), "50 %"]], (8, 4.5, 4.5))
    d.text(t("**To accept it,** answer this message with your approval.", "**Para aceptarla,** responde este mensaje con tu aprobación."), before=6, after=30)
    d.text(t("**Your name**  ·  Phone  ·  Email", "**Tu nombre**  ·  Teléfono  ·  Correo"), after=0)
    d.page_numbers()
    d.save(path)


def invoice(path):
    d = Document(GREEN, margin=2.5)
    d.text(t("Invoice", "Cuenta de cobro"), "Title", align="right", after=0)
    d.text(t("No. 001", "N.º 001"), "Subtitle", align="right", after=4)
    d.rule(after=12)
    d.text(t("City, day month year", "Ciudad, día de mes de año"), after=18)
    d.text(t("**Client's name**", "**Nombre de la empresa o persona**"), align="center", size=13, after=0)
    d.text(t("Tax ID: …", "NIT o C. C.: …"), align="center", after=14)
    d.text(t("OWES", "DEBE A"), align="center", bold=True, color=GREEN, size=13, after=14)
    d.text(t("**Your full name**", "**Tu nombre completo**"), align="center", size=13, after=0)
    d.text(t("ID: …", "C. C.: …"), align="center", after=18)
    d.text(t("The sum of **$ 850** (eight hundred and fifty dollars), for:", "La suma de **$ 850.000** (ochocientos cincuenta mil pesos), por concepto de:"), after=8)
    d.table([[t("Service", "Servicio"), t("Date", "Fecha"), t("Amount", "Valor")], [t("What you did", "Lo que hiciste"), t("Date", "Fecha"), t("$ 600", "$ 600.000")],
             [t("Something else", "Otro servicio"), t("Date", "Fecha"), t("$ 250", "$ 250.000")], ["", "**Total**", t("**$ 850**", "**$ 850.000**")]], (9, 3.6, 4), align="lrr")
    d.heading(t("How to pay", "Datos para el pago"), 2)
    d.text(t("Bank, kind of account and number", "Banco, tipo de cuenta y número"), after=2)
    d.text(t("In the name of: your name", "A nombre de: tu nombre"), after=40)
    d.text("______________________________", color=MUTED, after=0)
    d.text(t("**Your full name**", "**Tu nombre completo**"), after=0)
    d.text(t("ID  ·  Phone  ·  Email", "C. C.  ·  Teléfono  ·  Correo"), color=MUTED)
    d.save(path)


def paper(path):
    d = Document(INK, margin=2.54, size=12)
    d.doc.styles["Normal"].paragraph_format.line_spacing = 2
    for name in ("Title", "Heading 1", "Heading 2"):
        d.doc.styles[name].font.size = Pt(12 if name != "Title" else 14)
    d.doc.styles["Heading 1"].paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
    d.text(before=110)
    d.text(t("Title of the paper: it says what it is about in no more than twelve words", "Título del trabajo: dice de qué trata en no más de doce palabras"), "Title", align="center", after=24)
    for line in t(["Name Surname", "Faculty, Institution", "Course: code and name", "Teacher's name", "Day month year"],
                  ["Nombre Apellido", "Facultad, Institución", "Curso: código y nombre", "Nombre del docente", "Día de mes de año"]):
        d.text(line, align="center", after=0)
    d.page_break()
    d.heading(t("Abstract", "Resumen"))
    d.text(t("Between 150 and 250 words in one paragraph: the subject, the method, the results and the conclusion.",
             "Entre 150 y 250 palabras en un solo párrafo: el tema, el método, los resultados y la conclusión."))
    d.text(t("Keywords: first, second, third", "Palabras clave: primera, segunda, tercera"), italic=True)
    d.page_break()

    def body(text):
        d.text(text).paragraph_format.first_line_indent = Cm(1.27)

    d.heading(t("Introduction", "Introducción"))
    body(t("Present the subject and why it matters. When you use an idea of another author, cite them (Surname, 2024).",
           "Presenta el tema y por qué importa. Cuando uses una idea de otro autor, cítalo (Apellido, 2024)."))
    d.heading(t("Method", "Metodología"))
    body(t("How the work was done, so that someone else could do it again.", "Cómo se hizo el trabajo, de modo que otra persona pueda repetirlo."))
    d.heading(t("Results", "Resultados"))
    body(t("What was found, with its tables and figures.", "Lo que se encontró, con sus tablas y figuras."))
    d.heading(t("Discussion", "Discusión"))
    body(t("What the results mean and what they are compared with (Surname & Surname, 2023, p. 15).",
           "Qué significan los resultados y con qué se comparan (Apellido y Apellido, 2023, p. 15)."))
    d.heading(t("Conclusions", "Conclusiones"))
    body(t("The answer to the question of the introduction.", "La respuesta a la pregunta de la introducción."))
    d.page_break()
    d.heading(t("References", "Referencias"))
    for reference in t(["Surname, N. (2024). *Title of the book*. Publisher.", "Surname, N., & Surname, N. (2023). Title of the article. *Name of the journal, 12*(3), 10–25."],
                       ["Apellido, N. (2024). *Título del libro*. Editorial.", "Apellido, N. y Apellido, N. (2023). Título del artículo. *Nombre de la revista, 12*(3), 10–25."]):
        paragraph = d.doc.add_paragraph()
        for i, part in enumerate(reference.split("*")):
            paragraph.add_run(part).italic = bool(i % 2) or None
        paragraph.paragraph_format.left_indent = Cm(1.27)
        paragraph.paragraph_format.first_line_indent = Cm(-1.27)
    d.page_numbers()
    d.save(path)


def visit(path):
    d = Document(TEAL, margin=2)
    d.text(t("Technical visit report", "Informe de visita técnica"), "Title", after=2)
    d.text(t("Inspection of an electrical installation", "Inspección de una instalación eléctrica"), "Subtitle", after=8)
    table = d.table([[t("**Client**", "**Cliente**"), "", t("**Date**", "**Fecha**"), ""], [t("**Address**", "**Dirección**"), "", t("**Order**", "**Orden n.º**"), ""],
                     [t("**Contact**", "**Contacto**"), "", t("**Technician**", "**Técnico**"), ""]], (3, 6.6, 3, 4.9), header=False, sides=True)
    for row in table.rows:
        for c in (0, 2):
            d.shade(row.cells[c], "E6F2F1")
    d.heading(t("Reason for the visit", "Motivo de la visita"))
    d.text(t("What the client reported, and since when.", "Lo que reportó el cliente y desde cuándo."))
    d.heading(t("What was checked", "Lista de verificación"))
    ok, no = t("OK", "Cumple"), t("No", "No cumple")
    d.table([[t("Item", "Elemento"), ok, no, t("Remarks", "Observaciones")]] + [[item, "☐", "☐", ""] for item in t(
        ["Main panel: covers, labels and tightness", "Protections according to the conductor", "Grounding and equipotential bonding", "Colour code of the conductors", "Safety distances", "Outlets with ground fault protection"],
        ["Tablero: tapas, rótulos y apriete", "Protecciones acordes con el conductor", "Puesta a tierra y equipotencialidad", "Código de colores de los conductores", "Distancias de seguridad", "Tomas con protección de falla a tierra"])],
        (7.6, 1.9, 2.2, 5.8))
    d.heading(t("Measurements", "Mediciones"))
    d.table([[t("Point", "Punto"), t("Voltage (V)", "Tensión (V)"), t("Current (A)", "Corriente (A)"), t("Remarks", "Observaciones")],
             [t("L1 – N", "F1 – N"), "", "", ""], [t("L2 – N", "F2 – N"), "", "", ""], [t("L3 – N", "F3 – N"), "", "", ""], [t("Ground resistance (Ω)", "Resistencia de tierra (Ω)"), "", "", ""]], (5.5, 3.2, 3.2, 5.6))
    d.heading(t("What was found", "Hallazgos"))
    d.bullets(t(["Finding, with its risk: high, medium or low.", "Finding, with its picture: Insert > Photo."], ["Hallazgo, con su riesgo: alto, medio o bajo.", "Hallazgo, con su foto: Insertar > Foto."]), numbered=True)
    d.heading(t("What to do", "Recomendaciones"))
    d.table([[t("Action", "Acción"), t("Priority", "Prioridad"), t("Before", "Antes de")], ["", t("High", "Alta"), ""], ["", t("Medium", "Media"), ""]], (10.5, 3.3, 3.7))
    d.text(after=26)
    left, right = d.columns((8.7, 8.7))
    for cell, who in ((left, t("Technician", "Técnico")), (right, t("Client", "Cliente"))):
        d.text("__________________________", color=MUTED, after=0, where=cell)
        d.text(who, where=cell)
        d.filled(cell)
    d.page_numbers()
    d.save(path)


# --------------------------------------------------------------------------------------------
# Spreadsheets

THIN = Side(style="thin", color="D9DEE5")


class Sheet:
    def __init__(self, name, accent, widths):
        self.book = openpyxl.Workbook()
        self.accent = accent
        self.first = self.start(self.book.active, name, widths)

    def start(self, sheet, name, widths):
        sheet.title = name
        sheet.sheet_view.showGridLines = False
        for i, width in enumerate(widths):
            sheet.column_dimensions[get_column_letter(i + 1)].width = width
        self.sheet = sheet
        return sheet

    def add(self, name, widths):
        return self.start(self.book.create_sheet(), name, widths)

    def title(self, title, subtitle, last):
        s = self.sheet
        s.row_dimensions[1].height, s.row_dimensions[2].height = 34, 20
        s["A1"], s["A2"] = title, subtitle
        s["A1"].font = Font("Calibri", 20, bold=True, color=self.accent)
        s["A1"].alignment = Alignment(vertical="center")
        s["A2"].font = Font("Calibri", 11, color=MUTED)
        for c in range(1, last + 1):
            s.cell(2, c).border = Border(bottom=Side(style="medium", color=self.accent))

    def row(self, r, values, c=1, bold=False, fill=None, color=INK, formats=None, border=True, align=None, size=11):
        for i, value in enumerate(values):
            cell = self.sheet.cell(r, c + i, value)
            cell.font = Font("Calibri", size, bold=bold, color=color)
            if fill:
                cell.fill = PatternFill("solid", fgColor=fill)
            if border:
                cell.border = Border(top=THIN, bottom=THIN, left=THIN, right=THIN)
            if formats and i < len(formats) and formats[i]:
                cell.number_format = formats[i]
            if align and i < len(align):
                cell.alignment = Alignment(horizontal={"l": "left", "c": "center", "r": "right"}[align[i]], vertical="center", wrap_text=True)

    def header(self, r, values, c=1):
        self.sheet.row_dimensions[r].height = 24
        self.row(r, values, c, bold=True, fill=self.accent, color="FFFFFF", align="c" * len(values))

    def inputs(self, cells):
        """Where one writes: a soft background."""
        for row in self.sheet[cells] if ":" in cells else ((self.sheet[cells],),):
            for cell in row:
                cell.fill = PatternFill("solid", fgColor="FFF8E1")

    def choices(self, cells, values):
        rule = DataValidation(type="list", formula1='"' + ",".join(values) + '"', allow_blank=True)
        self.sheet.add_data_validation(rule)
        rule.add(cells)

    def save(self, path):
        for sheet in self.book:
            sheet.page_setup.orientation = "landscape" if sheet.max_column > 7 else "portrait"
            sheet.page_setup.paperSize = 1
            sheet.page_setup.fitToWidth, sheet.page_setup.fitToHeight = 1, 0
            sheet.sheet_properties.pageSetUpPr = openpyxl.worksheet.properties.PageSetupProperties(fitToPage=True)
        self.book.properties.creator = ""
        self.book.save(path)


MONEY = '"$" #,##0'


def budget(path):
    b = Sheet(t("Budget", "Presupuesto"), GREEN, (26, 15, 15, 15, 3, 22, 15))
    b.title(t("Monthly budget", "Presupuesto mensual"), t("Write in the yellow cells; the rest adds up by itself", "Escribe en las celdas amarillas; lo demás se suma solo"), 7)
    k = 1000 if language == "es" else 1
    b.header(4, t(("Income", "Planned", "Real", "Difference"), ("Ingresos", "Planeado", "Real", "Diferencia")))
    for i, (name, value) in enumerate(zip(t(("Salary", "Extra work", "Other"), ("Salario", "Trabajos extra", "Otros")), (2400, 350, 0))):
        b.row(5 + i, (name, value * k, value * k, f"=C{5 + i}-B{5 + i}"), formats=(None, MONEY, MONEY, MONEY))
    b.row(8, ("Total", "=SUM(B5:B7)", "=SUM(C5:C7)", "=SUM(D5:D7)"), bold=True, fill="E7F3EC", formats=(None, MONEY, MONEY, MONEY))
    b.header(10, t(("Expenses", "Planned", "Real", "Difference"), ("Gastos", "Planeado", "Real", "Diferencia")))
    names = t(("Rent", "Food", "Transport", "Utilities", "Internet and phone", "Health", "Studies", "Leisure", "Savings", "Other"),
              ("Arriendo", "Mercado", "Transporte", "Servicios públicos", "Internet y celular", "Salud", "Estudio", "Salidas", "Ahorro", "Otros"))
    for i, (name, value, real) in enumerate(zip(names, (800, 450, 180, 160, 70, 90, 150, 120, 300, 60), (800, 480, 165, 172, 70, 40, 150, 160, 300, 35))):
        b.row(11 + i, (name, value * k, real * k, f"=B{11 + i}-C{11 + i}"), formats=(None, MONEY, MONEY, MONEY))
    b.row(21, ("Total", "=SUM(B11:B20)", "=SUM(C11:C20)", "=SUM(D11:D20)"), bold=True, fill="E7F3EC", formats=(None, MONEY, MONEY, MONEY))
    for cells in ("B5:C7", "B11:C20"):
        b.inputs(cells)
    b.header(4, (t("Summary", "Resumen"), ""), 6)
    b.sheet.merge_cells("F4:G4")
    b.row(5, (t("Income", "Ingresos"), "=C8"), 6, formats=(None, MONEY))
    b.row(6, (t("Expenses", "Gastos"), "=C21"), 6, formats=(None, MONEY))
    b.row(7, (t("Left", "Te queda"), "=G5-G6"), 6, bold=True, formats=(None, MONEY))
    b.row(8, (t("Spent of the income", "Gastado del ingreso"), '=IF(G5=0,0,G6/G5)'), 6, formats=(None, "0%"))
    bad = PatternFill("solid", bgColor="FBE4E6")
    b.sheet.conditional_formatting.add("D5:D7", CellIsRule(operator="lessThan", formula=["0"], font=Font(color=RED), fill=bad))
    b.sheet.conditional_formatting.add("D11:D20", CellIsRule(operator="lessThan", formula=["0"], font=Font(color=RED), fill=bad))
    b.sheet.conditional_formatting.add("G7", CellIsRule(operator="lessThan", formula=["0"], font=Font(color=RED)))
    chart = DoughnutChart()
    chart.title = t("Where it goes", "En qué se va")
    chart.add_data(Reference(b.sheet, min_col=3, min_row=11, max_row=20))
    chart.set_categories(Reference(b.sheet, min_col=1, min_row=11, max_row=20))
    chart.holeSize, chart.width, chart.height = 55, 9.5, 8.5
    b.sheet.add_chart(chart, "F10")
    b.save(path)


def loan(path):
    b = Sheet(t("Loan", "Préstamo"), BLUE, (10, 16, 16, 16, 16, 18))
    b.title(t("Loan payments", "Cuotas de un préstamo"), t("Change the yellow cells: up to 120 months", "Cambia las celdas amarillas: hasta 120 meses"), 6)
    s = b.sheet
    amount = 20000000 if language == "es" else 20000
    for i, (name, value, form) in enumerate((
        (t("Amount", "Monto"), amount, MONEY), (t("Yearly rate (effective)", "Tasa anual efectiva"), 0.18, "0.00%"), (t("Months", "Meses"), 36, "0"),
        (t("Monthly rate", "Tasa mensual"), "=(1+C5)^(1/12)-1", "0.000%"), (t("Monthly payment", "Cuota mensual"), "=-PMT(C7,C6,C4)", MONEY), (t("Interest in total", "Total de intereses"), "=C8*C6-C4", MONEY),
    )):
        r = 4 + i
        b.row(r, (name, None), 1, bold=i == 4)
        s.merge_cells(start_row=r, start_column=1, end_row=r, end_column=2)
        b.row(r, (value,), 3, bold=i == 4, formats=(form,))
    b.inputs("C4:C6")
    b.header(11, t(("Month", "Payment", "Interest", "Principal", "Extra payment", "Balance"), ("Mes", "Cuota", "Intereses", "Abono a capital", "Abono extra", "Saldo")))
    for i in range(120):
        r = 12 + i
        before = "$C$4" if i == 0 else f"F{r - 1}"
        number = 1 if i == 0 else f'=IF(OR(A{r - 1}="",A{r - 1}>=$C$6,F{r - 1}<1),"",A{r - 1}+1)'
        b.row(r, (number, f'=IF(A{r}="","",MIN($C$8,{before}*(1+$C$7)))', f'=IF(A{r}="","",{before}*$C$7)', f'=IF(A{r}="","",B{r}-C{r})', None,
                  f'=IF(A{r}="","",MAX(0,{before}-D{r}-E{r}))'), formats=("0", MONEY, MONEY, MONEY, MONEY, MONEY), align="crrrrr")
    b.inputs("E12:E131")
    s.freeze_panes = "A12"
    chart = LineChart()
    chart.title = t("Balance", "Saldo")
    chart.add_data(Reference(s, min_col=6, min_row=12, max_row=47))
    chart.legend, chart.width, chart.height = None, 9.5, 4.2
    chart.x_axis.delete = chart.y_axis.delete = False
    s.add_chart(chart, "D3")
    b.save(path)


def inventory(path):
    b = Sheet(t("Inventory", "Inventario"), TEAL, (11, 30, 16, 11, 11, 11, 11, 14, 14, 13))
    b.title(t("Inventory", "Inventario"), t("What is about to run out is marked by itself", "Lo que está por agotarse se marca solo"), 10)
    b.row(3, (t("Value of the stock", "Valor del inventario"), None, "=SUM(I6:I205)"), border=False, bold=True, formats=(None, None, MONEY))
    b.row(3, (t("To order", "Por pedir"), None, '=COUNTIF(J6:J205,"' + t("Order", "Pedir") + '")'), 5, border=False, bold=True)
    b.header(5, t(("Code", "Product", "Category", "At start", "In", "Out", "Stock", "Cost", "Value", "State"),
                  ("Código", "Producto", "Categoría", "Inicial", "Entradas", "Salidas", "Existencias", "Costo", "Valor", "Estado")))
    items = t((("Cable 12 AWG (m)", "Cables"), ("Breaker 20 A", "Protections"), ("Double outlet", "Fittings"), ("LED panel 18 W", "Lighting"), ("EMT pipe 1/2\"", "Pipes")),
              (("Cable 12 AWG (m)", "Cables"), ("Breaker 20 A", "Protecciones"), ("Toma doble", "Accesorios"), ("Panel LED 18 W", "Iluminación"), ("Tubo EMT 1/2\"", "Tubería")))
    k = 1000 if language == "es" else 1
    figures = ((500, 200, 450, 3), (40, 0, 12, 18), (60, 20, 74, 9), (25, 10, 8, 22), (80, 0, 71, 15))
    for i in range(200):
        r = 6 + i
        name, category = items[i] if i < len(items) else (None, None)
        start, added, out, cost = figures[i] if i < len(items) else (None,) * 4
        b.row(r, (f"P-{i + 1:03d}" if i < len(items) else None, name, category, start, added, out, f'=IF(B{r}="","",D{r}+E{r}-F{r})', cost * k if cost else None,
                  f'=IF(B{r}="","",G{r}*H{r})', f'=IF(B{r}="","",IF(G{r}<=0,"{t("Out", "Agotado")}",IF(G{r}<$H$3,"{t("Order", "Pedir")}","OK")))'),
              formats=(None, None, None, "0", "0", "0", "0", MONEY, MONEY), align="llllrrrrrc".replace("lllll", "lllrr"))
    s = b.sheet
    b.row(3, (10,), 8, formats=("0",))
    b.row(3, (t("← order below", "← pedir por debajo de"),), 9, border=False, color=MUTED, size=10)
    b.inputs("H3")
    s.conditional_formatting.add("J6:J205", CellIsRule(operator="equal", formula=[f'"{t("Out", "Agotado")}"'], fill=PatternFill("solid", bgColor="FBD5D9"), font=Font(color=RED, bold=True)))
    s.conditional_formatting.add("J6:J205", CellIsRule(operator="equal", formula=[f'"{t("Order", "Pedir")}"'], fill=PatternFill("solid", bgColor="FDEBC8"), font=Font(color=ORANGE, bold=True)))
    s.freeze_panes = "C6"
    s.auto_filter.ref = "A5:J205"
    b.save(path)


def hours(path):
    b = Sheet(t("Hours", "Horas"), PURPLE, (15, 12, 12, 12, 12, 12, 26))
    b.title(t("Hours worked", "Control de horas"), t("Name  ·  Week from … to …", "Nombre  ·  Semana del … al …"), 7)
    b.header(4, t(("Day", "In", "Out", "Break (h)", "Hours", "Overtime", "Remarks"), ("Día", "Entrada", "Salida", "Descanso (h)", "Horas", "Extra", "Observaciones")))
    days = t(("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"), ("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"))
    for i, day in enumerate(days):
        r = 5 + i
        works = i < 5
        b.row(r, (day, datetime.time(8, 0) if works else None, datetime.time(17, 30 if i == 2 else 0) if works else None, 1 if works else None,
                  f'=IF(OR(B{r}="",C{r}=""),0,MOD(C{r}-B{r},1)*24-D{r})', f"=MAX(0,E{r}-$C$14)", None), formats=(None, "h:mm", "h:mm", "0.0", "0.0", "0.0"), align="lcccccl")
    b.row(12, ("Total", None, None, None, "=SUM(E5:E11)", "=SUM(F5:F11)", None), bold=True, fill="F1ECFB", formats=(None, None, None, None, "0.0", "0.0"), align="lcccccl")
    for i, (name, value, form) in enumerate(((t("Hours of a day", "Horas de un día"), 8, "0.0"), (t("Price of the hour", "Valor de la hora"), 12000 if language == "es" else 12, MONEY),
                                             (t("Overtime is paid at", "La extra se paga a"), 1.25, '0.00"×"'), (t("To be paid", "Total a pagar"), "=(E12-F12)*C15+F12*C15*C16", MONEY))):
        r = 14 + i
        b.row(r, (name, None), bold=i == 3)
        b.sheet.merge_cells(start_row=r, start_column=1, end_row=r, end_column=2)
        b.row(r, (value,), 3, bold=i == 3, formats=(form,))
    b.inputs("B5:D11")
    b.inputs("C14:C16")
    b.save(path)


def schedule(path):
    weeks = 26
    b = Sheet(t("Schedule", "Cronograma"), ORANGE, (30, 16, 12, 9, 12, 9) + (3.2,) * weeks)
    b.title(t("Project schedule", "Cronograma del proyecto"), t("The bars follow the dates and the progress", "Las barras siguen las fechas y el avance"), 6 + weeks)
    s = b.sheet
    b.row(3, (t("The project starts on", "El proyecto empieza el"), None, datetime.date(2027, 1, 11)), border=False, bold=True, formats=(None, None, "d/mm/yyyy" if language == "es" else "m/d/yyyy"))
    b.inputs("C3")
    b.header(5, t(("Activity", "Who", "Start", "Days", "End", "Done"), ("Actividad", "Responsable", "Inicio", "Días", "Fin", "Avance")))
    for w in range(weeks):
        cell = s.cell(5, 7 + w, "=$C$3" if w == 0 else f"={get_column_letter(6 + w)}5+7")
        cell.number_format, cell.font = "d", Font("Calibri", 8, bold=True, color="FFFFFF")
        cell.fill, cell.alignment = PatternFill("solid", fgColor=ORANGE), Alignment(horizontal="center", vertical="center")
        month = s.cell(4, 7 + w, f'=IF(OR({w}=0,MONTH({get_column_letter(7 + w)}5)<>MONTH({get_column_letter(7 + w)}5-7)),{get_column_letter(7 + w)}5,"")')
        month.number_format, month.font = "mmm", Font("Calibri", 9, bold=True, color=MUTED)
    names = t(("Kick-off", "Studies and design", "Permits", "Purchases", "Civil works", "Installation", "Tests", "Delivery"),
              ("Inicio", "Estudios y diseños", "Permisos", "Compras", "Obra civil", "Montaje", "Pruebas", "Entrega"))
    starts, lengths, done = (0, 3, 17, 24, 45, 66, 108, 122), (3, 21, 30, 21, 28, 42, 14, 5), (1, 1, 0.6, 0.3, 0, 0, 0, 0)
    form = "d/mm/yyyy" if language == "es" else "m/d/yyyy"
    for i in range(24):
        r = 6 + i
        has = i < len(names)
        b.row(r, (names[i] if has else None, None, f"=$C$3+{starts[i]}" if has else None, lengths[i] if has else None, f'=IF(OR(C{r}="",D{r}=""),"",C{r}+D{r}-1)', done[i] if has else None),
              formats=(None, None, form, "0", form, "0%"), align="llcccc")
        for w in range(weeks):
            s.cell(r, 7 + w).border = Border(left=Side(style="hair", color="E5E7EB"), bottom=Side(style="hair", color="E5E7EB"))
    b.inputs("C6:D29")
    b.inputs("F6:F29")
    bars = f"G6:{get_column_letter(6 + weeks)}29"
    s.conditional_formatting.add(bars, FormulaRule(formula=['AND($C6<>"",$D6<>"",G$5+6>=$C6,G$5<=$C6+$D6*$F6-1,$F6>0)'], fill=PatternFill("solid", bgColor=ORANGE), stopIfTrue=True))
    s.conditional_formatting.add(bars, FormulaRule(formula=['AND($C6<>"",$D6<>"",G$5+6>=$C6,G$5<=$E6)'], fill=PatternFill("solid", bgColor="F3C9A8")))
    s.conditional_formatting.add("F6:F29", DataBarRule(start_type="num", start_value=0, end_type="num", end_value=1, color="F0A56B"))
    s.freeze_panes = "B6"
    b.save(path)


def loads(path):
    b = Sheet(t("Loads", "Cargas"), RED, (9, 30, 11, 12, 10, 12, 12, 12, 12, 14))
    b.title(t("Table of electrical loads", "Cuadro de cargas"), t("The current, the breaker and the conductor of each circuit are suggested: check them with the code that applies",
                                                               "La corriente, el breaker y el conductor de cada circuito son una sugerencia: verifícalos con la norma que aplica"), 10)
    s = b.sheet
    for i, (name, value, form) in enumerate(((t("Phase voltage (V)", "Tensión fase-neutro (V)"), 120, "0"), (t("Line voltage (V)", "Tensión línea-línea (V)"), 208, "0"), (t("Demand factor", "Factor de demanda"), 0.8, "0%"))):
        b.row(4 + i, (name, None), bold=False)
        s.merge_cells(start_row=4 + i, start_column=1, end_row=4 + i, end_column=2)
        b.row(4 + i, (value,), 3, formats=(form,))
    b.inputs("C4:C6")
    b.header(8, t(("Circuit", "Description", "Phases", "Load (W)", "PF", "VA", "Current (A)", "Design (A)", "Breaker (A)", "Conductor (Cu)"),
                  ("Circuito", "Descripción", "Fases", "Carga (W)", "FP", "VA", "Corriente (A)", "Diseño (A)", "Breaker (A)", "Conductor (Cu)")))
    s.row_dimensions[8].height = 32
    names = t(("Lighting", "Kitchen outlets", "General outlets", "Water heater", "Air conditioner", "Pump"), ("Iluminación", "Tomas de cocina", "Tomas generales", "Calentador de agua", "Aire acondicionado", "Bomba"))
    data = ((1, 900, 0.95), (1, 1500, 1), (1, 1200, 0.95), (2, 3500, 1), (2, 2400, 0.9), (3, 3000, 0.85))
    for i in range(30):
        r = 9 + i
        has = i < len(names)
        phases, watts, factor = data[i] if has else (None,) * 3
        b.row(r, (i + 1, names[i] if has else None, phases, watts, factor, f'=IF(D{r}="","",D{r}/E{r})',
                  f'=IF(D{r}="","",IF(C{r}=1,F{r}/$C$4,IF(C{r}=2,F{r}/$C$5,F{r}/(SQRT(3)*$C$5))))', f'=IF(D{r}="","",1.25*G{r})',
                  f'=IF(D{r}="","",INDEX({t("Tables", "Tablas")}!$A$4:$A$15,MIN(12,1+SUMPRODUCT(--({t("Tables", "Tablas")}!$A$4:$A$15<H{r})))))',
                  f'=IF(D{r}="","",INDEX({t("Tables", "Tablas")}!$B$4:$B$15,MATCH(I{r},{t("Tables", "Tablas")}!$A$4:$A$15,0)))'),
              formats=("0", None, "0", "#,##0", "0.00", "#,##0", "0.0", "0.0", "0", None), align="clcrcrrrcc")
    b.inputs("B9:E38")
    b.choices("C9:C38", ("1", "2", "3"))
    b.row(39, ("Total", None, None, "=SUM(D9:D38)", None, "=SUM(F9:F38)", None, None, None, None), bold=True, fill="FBE9ED", formats=(None, None, None, "#,##0", None, "#,##0"), align="llcrcrrrcc")
    b.row(41, (t("Demand (VA)", "Demanda (VA)"), None, "=F39*C6"), bold=True, formats=(None, None, "#,##0"))
    s.merge_cells("A41:B41")
    b.row(42, (t("Three-phase current of the feeder (A)", "Corriente trifásica del alimentador (A)"), None, "=C41/(SQRT(3)*C5)"), bold=True, formats=(None, None, "0.0"))
    s.merge_cells("A42:B42")
    s.freeze_panes = "C9"
    b.add(t("Tables", "Tablas"), (16, 18, 50))
    b.title(t("Breakers and conductors", "Breakers y conductores"), t("Copper at 60/75 °C, no more than three conductors: change it to your code's", "Cobre a 60/75 °C, no más de tres conductores: cámbiala por la de tu norma"), 3)
    b.header(3, t(("Breaker (A)", "Conductor (AWG)"), ("Breaker (A)", "Conductor (AWG)")))
    for i, (breaker, wire) in enumerate(((15, "14"), (20, "12"), (30, "10"), (40, "8"), (50, "6"), (60, "4"), (70, "4"), (80, "3"), (100, "1"), (125, "1/0"), (150, "1/0"), (200, "3/0"))):
        b.row(4 + i, (breaker, wire), align="cc")
    b.book.active = 0
    b.save(path)


def grades(path):
    b = Sheet(t("Grades", "Notas"), BLUE, (30, 13, 13, 13, 13, 13, 15))
    b.title(t("Grades", "Notas del curso"), t("What each one is worth is in the yellow row, and must add up to 100 %", "Lo que vale cada una está en la fila amarilla y debe sumar 100 %"), 7)
    top, passing = (100, 60) if language == "en" else (5, 3)
    form = "0" if language == "en" else "0.0"
    b.row(3, (t("Passes with", "Se aprueba con"), passing), bold=True, formats=(None, form))
    b.inputs("B3")
    b.header(5, t(("Student", "Test 1", "Test 2", "Project", "Homework", "Final", "Average"), ("Estudiante", "Parcial 1", "Parcial 2", "Proyecto", "Talleres", "Final", "Definitiva")))
    b.row(6, (t("Worth", "Porcentaje"), 0.2, 0.2, 0.25, 0.1, 0.25, "=SUM(B6:F6)"), bold=True, formats=(None,) + ("0%",) * 6, align="lcccccc")
    b.inputs("B6:F6")
    figures = ((4.2, 3.8, 4.5, 5, 4), (3, 2.4, 3.6, 4, 2.8), (2.1, 3, 2.5, 3, 2.7), (4.8, 4.6, 5, 5, 4.7))
    for i in range(40):
        r = 7 + i
        marks = [round(m / 5 * top, 1) for m in figures[i]] if i < len(figures) else [None] * 5
        b.row(r, [t("Name Surname", "Nombre Apellido") if i < len(figures) else None] + marks + [f'=IF(COUNT(B{r}:F{r})=0,"",SUMPRODUCT(B{r}:F{r},$B$6:$F$6)/$G$6)'], formats=(None,) + (form,) * 5 + ("0.0",), align="lcccccc")
    s = b.sheet
    s.conditional_formatting.add("B7:G46", FormulaRule(formula=["AND(ISNUMBER(B7),B7<$B$3)"], font=Font(color=RED, bold=True), fill=PatternFill("solid", bgColor="FBE4E6")))
    s.conditional_formatting.add("G6", FormulaRule(formula=["ROUND($G$6,4)<>1"], font=Font(color="FFFFFF"), fill=PatternFill("solid", bgColor=RED)))
    b.row(48, (t("Average of the course", "Promedio del curso"),) + tuple(f'=IF(COUNT({c}7:{c}46)=0,"",AVERAGE({c}7:{c}46))' for c in "BCDEFG"), bold=True, fill="E8EFFA", formats=(None,) + ("0.0",) * 6, align="lcccccc")
    s.freeze_panes = "B7"
    b.save(path)


# --------------------------------------------------------------------------------------------
# Presentations

class Slides:
    def __init__(self, accent, dark, second):
        self.accent, self.dark, self.second = accent, dark, second
        self.show = pptx.Presentation()
        self.show.slide_width, self.show.slide_height = Emu(12192000), Emu(6858000)
        self.theme()
        self.place()
        self.show.core_properties.author = ""

    def theme(self):
        """Its own colours and letters, so that everything that follows the theme has them."""
        part = next(r.target_part for r in self.show.slide_masters[0].part.rels.values() if r.reltype.endswith("/theme"))
        from lxml import etree
        root = etree.fromstring(part.blob)
        ns = {"a": "http://schemas.openxmlformats.org/drawingml/2006/main"}
        colors = {"dk1": INK, "lt1": "FFFFFF", "dk2": self.dark, "lt2": "F3F4F6", "accent1": self.accent, "accent2": self.second, "accent3": "0F766E",
                  "accent4": "B4500B", "accent5": "6D3FC0", "accent6": "6B7280", "hlink": self.accent, "folHlink": MUTED}
        for name, value in colors.items():
            node = root.find(f".//a:clrScheme/a:{name}", ns)
            for child in list(node):
                node.remove(child)
            etree.SubElement(node, "{%s}srgbClr" % ns["a"]).set("val", value)
        for font in ("majorFont", "minorFont"):
            root.find(f".//a:{font}/a:latin", ns).set("typeface", "Calibri")
        part._blob = etree.tostring(root, xml_declaration=True, encoding="UTF-8", standalone=True)

    def place(self):
        """The layouts were made for narrower slides."""
        master = self.show.slide_masters[0]
        for where in [master] + list(master.slide_layouts):
            for shape in where.placeholders:
                if shape._element.spPr.xfrm is not None:
                    shape.left, shape.width = int(shape.left * 12192000 / 9144000), int(shape.width * 12192000 / 9144000)
        title = next(p for p in master.placeholders if p.placeholder_format.type == 1)
        title.left, title.top, title.width, title.height = Inches(0.75), Inches(0.45), Inches(11.8), Inches(0.95)
        body = next(p for p in master.placeholders if p.placeholder_format.type == 2)
        body.left, body.top, body.width, body.height = Inches(0.75), Inches(1.6), Inches(11.8), Inches(4.9)
        from lxml import etree
        ns = {"a": "http://schemas.openxmlformats.org/drawingml/2006/main", "p": "http://schemas.openxmlformats.org/presentationml/2006/main"}
        styles = master._element.find("p:txStyles", ns)
        level = styles.find("p:titleStyle/a:lvl1pPr", ns)
        level.set("algn", "l")
        run = level.find("a:defRPr", ns)
        run.set("sz", "3200")
        run.set("b", "1")
        fill = run.find("a:solidFill", ns)
        fill.clear()
        etree.SubElement(fill, "{%s}schemeClr" % ns["a"]).set("val", "tx2")
        for i, size in enumerate(("2200", "2000", "1800", "1600", "1600"), 1):
            styles.find(f"p:bodyStyle/a:lvl{i}pPr/a:defRPr", ns).set("sz", size)

    def slide(self, layout, title=None):
        slide = self.show.slides.add_slide(self.show.slide_layouts[layout])
        if title is not None and slide.shapes.title is not None:
            slide.shapes.title.text = title
        return slide

    @staticmethod
    def box(slide, x, y, w, h, color, shape=MSO_SHAPE.RECTANGLE):
        box = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
        box.fill.solid()
        box.fill.fore_color.rgb = pptx.dml.color.RGBColor.from_string(color)
        box.line.fill.background()
        box.shadow.inherit = False
        return box

    @staticmethod
    def write(slide, x, y, w, h, lines, size=18, color=INK, bold=False, align=None, anchor=None):
        frame = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h)).text_frame
        frame.word_wrap = True
        if anchor:
            frame.vertical_anchor = MSO_ANCHOR.MIDDLE
        for i, line in enumerate([lines] if isinstance(lines, str) else lines):
            paragraph = frame.paragraphs[0] if i == 0 else frame.add_paragraph()
            run = paragraph.add_run()
            run.text = line
            run.font.size, run.font.bold = SlidePt(size), bold
            run.font.color.rgb = pptx.dml.color.RGBColor.from_string(color)
            if align:
                paragraph.alignment = PP_ALIGN.CENTER
        return frame

    def cover(self, title, subtitle, who):
        slide = self.slide(6)
        slide.background.fill.solid()
        slide.background.fill.fore_color.rgb = pptx.dml.color.RGBColor.from_string(self.dark)
        self.box(slide, 0, 0, 0.35, 7.5, self.accent)
        self.box(slide, 9.6, -1.6, 5.2, 5.2, self.accent, MSO_SHAPE.OVAL)
        self.box(slide, 11.1, 3.3, 3.2, 3.2, self.second, MSO_SHAPE.OVAL)
        self.write(slide, 1, 2.2, 8.4, 1.6, title, 46, "FFFFFF", True)
        self.write(slide, 1, 4.0, 8.2, 0.9, subtitle, 22, "E5E7EB")
        self.write(slide, 1, 6.3, 8.2, 0.5, who, 16, "C7CDD6")

    def bullets(self, title, items, notes=None):
        slide = self.slide(1, title)
        self.bar(slide)
        frame = slide.placeholders[1].text_frame
        for i, item in enumerate(items):
            paragraph = frame.paragraphs[0] if i == 0 else frame.add_paragraph()
            paragraph.text = item
            paragraph.space_after = SlidePt(12)
        if notes:
            slide.notes_slide.notes_text_frame.text = notes
        return slide

    def bar(self, slide):
        self.box(slide, 0, 0.55, 0.18, 0.75, self.accent)

    def cards(self, title, cards):
        slide = self.slide(5, title)
        self.bar(slide)
        width = (11.8 - 0.35 * (len(cards) - 1)) / len(cards)
        for i, (big, head, text) in enumerate(cards):
            x = 0.75 + i * (width + 0.35)
            self.box(slide, x, 1.8, width, 4.3, "F3F4F6", MSO_SHAPE.ROUNDED_RECTANGLE).adjustments[0] = 0.05
            self.write(slide, x + 0.2, 2.05, width - 0.4, 1, big, 40, self.accent, True)
            self.write(slide, x + 0.2, 3.1, width - 0.4, 0.6, head, 20, INK, True)
            self.write(slide, x + 0.2, 3.75, width - 0.4, 2.1, text, 16, MUTED)
        return slide

    def section(self, number, title):
        slide = self.slide(6)
        slide.background.fill.solid()
        slide.background.fill.fore_color.rgb = pptx.dml.color.RGBColor.from_string(self.accent)
        self.write(slide, 1, 1.9, 4, 1.4, number, 80, "FFFFFF", True)
        self.write(slide, 1, 3.5, 11, 1.2, title, 40, "FFFFFF", True)

    def chart(self, title, kind, categories, series, text):
        slide = self.slide(5, title)
        self.bar(slide)
        data = CategoryChartData()
        data.categories = categories
        for name, values in series:
            data.add_series(name, values)
        chart = slide.shapes.add_chart(kind, Inches(0.75), Inches(1.7), Inches(7.6), Inches(4.8), data).chart
        chart.has_legend = len(series) > 1 or kind == XL_CHART_TYPE.DOUGHNUT
        if chart.has_legend:
            chart.legend.position, chart.legend.include_in_layout = XL_LEGEND_POSITION.BOTTOM, False
        chart.font.size = SlidePt(14)
        self.write(slide, 8.7, 2.2, 3.9, 3.6, text, 20, INK)

    def save(self, path):
        self.show.save(path)


def pitch(path):
    s = Slides(BLUE, "10264D", "27B4A6")
    s.cover(t("Name of the project", "Nombre del proyecto"), t("What it does, in one sentence that anyone understands", "Qué hace, en una frase que cualquiera entienda"), t("Your name  ·  Month year", "Tu nombre  ·  Mes año"))
    s.bullets(t("The problem", "El problema"), t(["Who has it, and how often", "What it costs them today, in time or money", "How they get by without you"], ["Quién lo tiene y cada cuánto", "Qué le cuesta hoy, en tiempo o dinero", "Cómo se las arregla sin ti"]),
              t("Begin with a real case: one person, one day.", "Empieza con un caso real: una persona, un día."))
    s.bullets(t("The solution", "La solución"), t(["What you make, in one line", "Why it works better than what there is", "What someone sees the first time they use it"], ["Lo que haces, en una línea", "Por qué funciona mejor que lo que hay", "Lo que ve alguien la primera vez que lo usa"]))
    s.cards(t("How it works", "Cómo funciona"), [("1", t("First step", "Primer paso"), t("What the person does.", "Lo que hace la persona.")), ("2", t("Second step", "Segundo paso"), t("What happens by itself.", "Lo que pasa solo.")),
                                                ("3", t("Third step", "Tercer paso"), t("What they get.", "Lo que recibe."))])
    s.chart(t("How many it can reach", "A cuántas personas puede llegar"), XL_CHART_TYPE.COLUMN_CLUSTERED, ("2026", "2027", "2028", "2029"), [(t("Customers", "Clientes"), (120, 450, 1300, 3200))],
            t(["What the figures come from.", "Change them: touch the chart and Edit data."], ["De dónde salen las cifras.", "Cámbialas: toca el gráfico y Editar datos."]))
    s.bullets(t("What it costs and what it earns", "Cuánto cuesta y cuánto deja"), t(["What is needed to begin", "What is charged, and how", "When it pays for itself"], ["Lo que se necesita para empezar", "Qué se cobra y cómo", "Cuándo se paga solo"]))
    s.cards(t("The team", "El equipo"), [("A", t("Name", "Nombre"), t("What they do and what they have done.", "Qué hace y qué ha hecho.")), ("B", t("Name", "Nombre"), t("What they do and what they have done.", "Qué hace y qué ha hecho."))])
    s.bullets(t("What we ask for", "Lo que pedimos"), t(["One thing: money, a permit, a pilot", "What will be ready with it, and when", "How to reach us"], ["Una sola cosa: dinero, un permiso, un piloto", "Qué estará listo con eso y cuándo", "Cómo contactarnos"]))
    s.save(path)


def lesson(path):
    s = Slides(TEAL, "0B3B38", "F2A33A")
    s.cover(t("Subject of the lesson", "Tema de la exposición"), t("The question it answers", "La pregunta que responde"), t("Name  ·  Course  ·  Date", "Nombre  ·  Curso  ·  Fecha"))
    s.bullets(t("What we will see", "Lo que vamos a ver"), t(["What it is", "What it is for", "How it is done", "An example", "What to remember"], ["Qué es", "Para qué sirve", "Cómo se hace", "Un ejemplo", "Lo que hay que recordar"]))
    s.section("1", t("What it is", "Qué es"))
    s.bullets(t("The idea, in simple words", "La idea, en palabras sencillas"), t(["A definition of one line", "What it is compared with in daily life", "What it is not"], ["Una definición de una línea", "Con qué se compara en la vida diaria", "Lo que no es"]),
              t("Ask the class what they think it is before showing the definition.", "Pregunta al grupo qué cree que es antes de mostrar la definición."))
    s.section("2", t("How it is done", "Cómo se hace"))
    s.cards(t("Step by step", "Paso a paso"), [("1", t("Prepare", "Preparar"), t("What is needed.", "Lo que se necesita.")), ("2", t("Do", "Hacer"), t("What is done.", "Lo que se hace.")), ("3", t("Check", "Revisar"), t("How to know it is right.", "Cómo saber que quedó bien."))])
    s.bullets(t("An example", "Un ejemplo"), t(["The data", "What is done with it", "The result, and what it means"], ["Los datos", "Lo que se hace con ellos", "El resultado y qué significa"]))
    s.bullets(t("What to remember", "Para recordar"), t(["The first idea", "The second idea", "A question for the next class"], ["La primera idea", "La segunda idea", "Una pregunta para la próxima clase"]))
    s.save(path)


def results(path):
    s = Slides(ORANGE, "3A2115", "1D5FBF")
    s.cover(t("Results", "Resultados"), t("Name of the area  ·  First quarter", "Nombre del área  ·  Primer trimestre"), t("Your name  ·  Month year", "Tu nombre  ·  Mes año"))
    s.cards(t("The quarter in three figures", "El trimestre en tres cifras"), [("+12 %", t("Sales", "Ventas"), t("Against the last quarter.", "Frente al trimestre anterior.")), ("94 %", t("On time", "A tiempo"), t("Of what was promised.", "De lo prometido.")),
                                                                              ("4,6" if language == "es" else "4.6", t("Customers", "Clientes"), t("Their mark, out of 5.", "Su nota, sobre 5."))])
    months = t(("Jan", "Feb", "Mar"), ("Ene", "Feb", "Mar"))
    s.chart(t("Sales by month", "Ventas por mes"), XL_CHART_TYPE.COLUMN_CLUSTERED, months, [(t("Planned", "Planeado"), (80, 85, 90)), (t("Real", "Real"), (78, 91, 104))],
            t(["March was the best month.", "Say why here."], ["Marzo fue el mejor mes.", "Di aquí por qué."]))
    s.chart(t("Where it came from", "De dónde vino"), XL_CHART_TYPE.DOUGHNUT, t(("Shop", "Web", "Others"), ("Tienda", "Web", "Otros")), [(t("Sales", "Ventas"), (52, 36, 12))],
            t(["The web went from 28 % to 36 %."], ["La web pasó de 28 % a 36 %."]))
    s.bullets(t("What went well and what didn't", "Lo que salió bien y lo que no"), t(["What to keep on doing", "What to stop doing", "What to try"], ["Qué seguir haciendo", "Qué dejar de hacer", "Qué probar"]))
    s.bullets(t("Next quarter", "Próximo trimestre"), t(["Goal, with its figure and its date", "Who is in charge", "What is needed from others"], ["Meta, con su cifra y su fecha", "Quién está a cargo", "Qué se necesita de los demás"]))
    s.save(path)


TEMPLATES = (
    ("letter", "docx", letter), ("resume", "docx", resume), ("report", "docx", report), ("minutes", "docx", minutes), ("proposal", "docx", proposal), ("invoice", "docx", invoice),
    ("paper", "docx", paper), ("visit", "docx", visit), ("budget", "xlsx", budget), ("loan", "xlsx", loan), ("inventory", "xlsx", inventory), ("hours", "xlsx", hours),
    ("schedule", "xlsx", schedule), ("loads", "xlsx", loads), ("grades", "xlsx", grades), ("pitch", "pptx", pitch), ("lesson", "pptx", lesson), ("results", "pptx", results),
)


def picture(path, target):
    from PIL import Image
    with tempfile.TemporaryDirectory() as folder:
        subprocess.run(["soffice", "--headless", f"-env:UserInstallation=file://{folder}/profile", "--convert-to", "pdf", "--outdir", folder, path], check=True, capture_output=True, timeout=120)
        pdf = os.path.join(folder, os.path.splitext(os.path.basename(path))[0] + ".pdf")
        subprocess.run(["pdftoppm", "-r", "90", "-f", "1", "-l", "1", "-png", pdf, os.path.join(folder, "page")], check=True)
        page = next(f for f in os.listdir(folder) if f.startswith("page"))
        image = Image.open(os.path.join(folder, page)).convert("RGB")
        if path.endswith("xlsx"):
            # The beginning of the sheet, not the whole page it would be printed on
            from PIL import ImageChops
            left, top, right, bottom = ImageChops.invert(image).getbbox()
            width = right - left + 40
            image = image.crop((left - 20, max(0, top - 20), left - 20 + width, max(0, top - 20) + round(width * 0.75)))
        width = 360
        image = image.resize((width, round(image.height * width / image.width)), Image.LANCZOS)
        image.save(target, "WEBP", quality=70, method=6)


def main():
    global language
    target = sys.argv[1]
    only = sys.argv[2:]
    for language in LANGUAGES:
        folder = os.path.join(target, language)
        os.makedirs(folder, exist_ok=True)
        for name, extension, make in TEMPLATES:
            if only and name not in only:
                continue
            path = os.path.join(folder, f"{name}.{extension}")
            make(path)
            picture(path, os.path.join(folder, f"{name}.webp"))
            print(path, os.path.getsize(path))


if __name__ == "__main__":
    main()
