package lib.editors.gbase.nav

private const val WORDS_PER_MINUTE = 200

/** How long reading [words] takes, in whole minutes. */
fun readingMinutes(words: Int): Int = if (words <= 0) 0 else (words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE
