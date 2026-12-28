package lib.localai

import lib.localai.text.Markdown
import lib.localai.text.Markdown.Block
import lib.localai.text.Markdown.Span
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {

    private fun plain(text: String) = listOf(Span(text))

    @Test
    fun `paragraphs are apart by an empty line, and their lines are together`() = assertEquals(
        listOf(Block.Paragraph(plain("One line and another.")), Block.Paragraph(plain("The next."))),
        Markdown.blocks("One line\nand another.\n\n\nThe next.\n")
    )

    @Test
    fun `bold, italic, code and what is crossed out`() {
        assertEquals(
            listOf(Span("The "), Span("total", bold = true), Span(" is "), Span("large", italic = true), Span(": "), Span("=A1*2", code = true), Span(" "), Span("no", strike = true)),
            Markdown.spans("The **total** is *large*: `=A1*2` ~~no~~")
        )
        assertEquals(listOf(Span("both", bold = true, italic = true)), Markdown.spans("***both***"))
        assertEquals(listOf(Span("a "), Span("b", bold = true), Span(" c")), Markdown.spans("a __b__ c"))
    }

    @Test
    fun `marks that mark nothing are text`() {
        assertEquals(plain("2 * 3 * 4 = 24"), Markdown.spans("2 * 3 * 4 = 24"))
        assertEquals(plain("a_file_name"), Markdown.spans("a_file_name"))
        assertEquals(plain("an open ** one"), Markdown.spans("an open ** one"))
        assertEquals(plain("`"), Markdown.spans("`"))
        assertEquals(plain("5 * (2 + 1)"), Markdown.spans("5 \\* (2 + 1)"))
    }

    @Test
    fun `links are their words`() = assertEquals(plain("See the page now"), Markdown.spans("See [the page](https://example.org) now"))

    @Test
    fun `lists, with what is under each item`() = assertEquals(
        listOf(
            Block.Item(plain("One"), level = 0, number = null),
            Block.Item(plain("Its part"), level = 1, number = null),
            Block.Item(plain("Two, which goes on"), level = 0, number = null),
            Block.Item(plain("First"), level = 0, number = 1),
            Block.Item(plain("Second"), level = 0, number = 2)
        ),
        Markdown.blocks("- One\n  - Its part\n* Two,\n  which goes on\n\n1. First\n2) Second")
    )

    @Test
    fun `headings and lines across`() = assertEquals(
        listOf(Block.Heading(plain("Title"), 1), Block.Heading(plain("Part"), 3), Block.Rule, Block.Paragraph(plain("#hashtag"))),
        Markdown.blocks("# Title\n### Part ###\n---\n#hashtag")
    )

    @Test
    fun `code is as it was written, also while it's being written`() {
        assertEquals(listOf(Block.Code("=SUM(A1:A3)\n  **x**")), Markdown.blocks("```excel\n=SUM(A1:A3)\n  **x**\n```"))
        assertEquals(listOf(Block.Paragraph(plain("So:")), Block.Code("=SUM(")), Markdown.blocks("So:\n```\n=SUM("))
    }

    @Test
    fun `quotes`() = assertEquals(listOf(Block.Quote(plain("Words of the text"))), Markdown.blocks("> Words of\n> the text"))

    @Test
    fun `tables`() = assertEquals(
        listOf(Block.Table(listOf(listOf(plain("City"), plain("Sales")), listOf(plain("Cali"), listOf(Span("20", bold = true)))))),
        Markdown.blocks("| City | Sales |\n|:---|---:|\n| Cali | **20** |")
    )

    @Test
    fun `without marks, for a document or the clipboard`() = assertEquals(
        "Title\n\nThe total is large.\n\n• One\n    • Its part\n1. First\n\nCity\tSales\nCali\t20\n\n=A1",
        Markdown.withoutMarks("# Title\nThe **total** is large.\n- One\n  - Its part\n1. First\n\n| City | Sales |\n|---|---|\n| Cali | 20 |\n```\n=A1\n```")
    )

    @Test
    fun `text without marks stays as it is`() {
        val text = "Just a line.\n\nAnd 2 * 3."
        assertEquals(text, Markdown.withoutMarks(text))
    }

    @Test
    fun `as HTML, for a document`() {
        assertEquals("<h2>Pagos &amp; fechas</h2><p>El <b>5 de marzo</b>, a &lt;Ana&gt;.</p>", Markdown.toHtml("## Pagos & fechas\nEl **5 de marzo**, a <Ana>."))
        assertEquals(
            "<ul><li>one<ol><li>a</li><li>b</li></ol></li><li>two</li></ul><ol><li>x</li></ol><p>end</p>",
            Markdown.toHtml("- one\n  1. a\n  2. b\n- two\n1. x\n\nend")
        )
        assertEquals("<table border=\"1\"><tr><th>A</th><th>B</th></tr><tr><td>1</td><td><i>2</i></td></tr></table>", Markdown.toHtml("| A | B |\n|---|---|\n| 1 | *2* |"))
    }
}
