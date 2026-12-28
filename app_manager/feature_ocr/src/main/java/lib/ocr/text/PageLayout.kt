package lib.ocr.text

/** A page as it goes to Word or Excel, from the lines read on it. */
class PageLayout(private val lines: List<OcrLine>) {

    val blocks: List<ScanBlock> by lazy { ScanLayout.of(lines) }

    companion object {
        /**
         * The tables of [pages], for Excel. Where none is sure, text side by side is taken for one,
         * because the user asked for tables.
         */
        fun tables(pages: List<PageLayout>): List<ScanBlock.Table> = pages.flatMap { it.blocks }.filterIsInstance<ScanBlock.Table>()
            .ifEmpty { pages.flatMap { ScanLayout.of(it.lines, mayBeColumns = false) }.filterIsInstance<ScanBlock.Table>() }
    }
}
