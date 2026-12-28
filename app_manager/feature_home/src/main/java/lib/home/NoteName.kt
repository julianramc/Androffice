package lib.home

import java.util.Calendar
import java.util.Locale

/** The file of a note begun [at] a moment: it opens at once, nobody is asked for a name. */
fun noteName(title: String, at: Calendar = Calendar.getInstance()): String =
    title + String.format(
        Locale.ROOT, " %04d-%02d-%02d %02d.%02d.docx",
        at[Calendar.YEAR], at[Calendar.MONTH] + 1, at[Calendar.DAY_OF_MONTH], at[Calendar.HOUR_OF_DAY], at[Calendar.MINUTE]
    )
