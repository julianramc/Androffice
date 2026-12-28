package lib.editors.gbase.show

/** What a key does in a slide show, of a keyboard or a remote control, as in PowerPoint. By Android's key codes. */
enum class ShowKeys(private vararg val codes: Int) {
    /** Right, down, space, enter, page down, N, media next. */
    FORWARD(22, 20, 62, 66, 160, 93, 42, 87),

    /** Left, up, delete, page up, P, media previous. */
    BACK(21, 19, 67, 92, 44, 88),

    /** B and the point. */
    BLACK(30, 56),
    FIRST(122),
    LAST(123),

    /** Escape. */
    END(111);

    companion object {
        fun of(code: Int): ShowKeys? = entries.firstOrNull { code in it.codes }
    }
}
