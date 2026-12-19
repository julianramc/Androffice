package lib.search

/** The files whose text can be searched. */
enum class Kind {
    DOCX, XLSX, PPTX, ODF, PDF, TEXT, PICTURE;

    companion object {
        private val EXTENSIONS = mapOf(
            DOCX to setOf("docx", "docm", "dotx"),
            XLSX to setOf("xlsx", "xlsm", "xltx"),
            PPTX to setOf("pptx", "ppsx", "potx"),
            ODF to setOf("odt", "ods", "odp", "ott", "ots", "otp"),
            PDF to setOf("pdf"),
            TEXT to setOf("txt", "csv", "md", "log"),
            PICTURE to setOf("jpg", "jpeg", "png", "webp")
        )

        fun of(name: String): Kind? {
            val extension = name.substringAfterLast('.', "").lowercase()
            return EXTENSIONS.entries.firstOrNull { extension in it.value }?.key
        }
    }
}
