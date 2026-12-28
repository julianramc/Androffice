package lib.home

/** The templates of the app (tools/make_templates.py), each a document in English and in Spanish. */
enum class Template(val title: Int, val extension: String) {
    LETTER(R.string.home_template_letter, "docx"),
    RESUME(R.string.home_template_resume, "docx"),
    REPORT(R.string.home_template_report, "docx"),
    MINUTES(R.string.home_template_minutes, "docx"),
    PROPOSAL(R.string.home_template_proposal, "docx"),
    INVOICE(R.string.home_template_invoice, "docx"),
    PAPER(R.string.home_template_paper, "docx"),
    VISIT(R.string.home_template_visit, "docx"),
    BUDGET(R.string.home_template_budget, "xlsx"),
    SCHEDULE(R.string.home_template_schedule, "xlsx"),
    LOADS(R.string.home_template_loads, "xlsx"),
    INVENTORY(R.string.home_template_inventory, "xlsx"),
    LOAN(R.string.home_template_loan, "xlsx"),
    HOURS(R.string.home_template_hours, "xlsx"),
    GRADES(R.string.home_template_grades, "xlsx"),
    PITCH(R.string.home_template_pitch, "pptx"),
    LESSON(R.string.home_template_lesson, "pptx"),
    RESULTS(R.string.home_template_results, "pptx");

    val kind: DocumentKind get() = DocumentKind.of("template.$extension")

    /** Its place in the app's assets; [language]: the phone's. */
    fun document(language: String) = "${folder(language)}.$extension"

    fun picture(language: String) = "${folder(language)}.webp"

    private fun folder(language: String) = "gallery/${language.takeIf { it in LANGUAGES } ?: LANGUAGES.first()}/${name.lowercase()}"

    companion object {
        val LANGUAGES = listOf("en", "es")
    }
}
