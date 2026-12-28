package lib.editors.gbase.topbar

/**
 * The buttons (by index) that go into the menu so the others fit in [room]: those of [order], the
 * least needed first, only as many as it takes. [widths] has 0 for buttons that aren't shown.
 */
fun foldedButtons(widths: List<Int>, order: List<Int>, room: Int): Set<Int> {
    var needed = widths.sum()
    val folded = mutableSetOf<Int>()
    for (index in order) {
        if (needed <= room) break
        if (widths[index] == 0) continue
        folded += index
        needed -= widths[index]
    }
    return folded
}
