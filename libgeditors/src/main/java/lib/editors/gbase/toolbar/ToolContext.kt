package lib.editors.gbase.toolbar

/** What the floating toolbar is for, which tells the tools it shows. */
enum class ToolContext {
    /** The document is only read. */
    READING,
    /** Writing, or cells. */
    TEXT,
    /** Writing in a table of a document or a slide: with its rows and columns. */
    TABLE,
    /** A picture, shape or chart is selected. */
    DRAWING,
    /** A PDF that is changed: its tools depend on what is selected in it. */
    PDF;

    /** Whether bold, alignment and the others of text are there. */
    val hasText: Boolean get() = this == TEXT || this == TABLE
}

/** [inText]: the cursor is in text, also in a shape's. */
fun toolContext(editing: Boolean, isPdf: Boolean, drawing: Boolean, inTable: Boolean, inText: Boolean): ToolContext = when {
    !editing -> ToolContext.READING
    isPdf -> ToolContext.PDF
    inTable -> ToolContext.TABLE
    drawing && !inText -> ToolContext.DRAWING
    else -> ToolContext.TEXT
}
