package lib.ocr

import android.content.Context
import lib.ocr.office.ScanDocx
import lib.ocr.office.ScanXlsx
import lib.ocr.text.PageLayout
import java.text.DecimalFormatSymbols

/** Word and Excel files of the pages read from photos, scans and PDFs. */
object OfficeFiles {

    fun document(pages: List<PageLayout>): ByteArray = ScanDocx.write(pages.map { it.blocks })

    /** The tables of [pages], each on a sheet, or null if they have none. */
    fun workbook(context: Context, pages: List<PageLayout>): ByteArray? = PageLayout.tables(pages).ifEmpty { null }?.let { tables ->
        ScanXlsx.write(tables, DecimalFormatSymbols.getInstance().decimalSeparator) { context.getString(R.string.ocr_table_name, it) }
    }
}
