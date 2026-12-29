package lib.editors.gbase.tools

/**
 * Whether Enter is for the list of functions under the formula bar or for the cell. The list follows
 * what is typed a moment later, and Android keeps its first one selected: only one the user has gone
 * to since then is taken; else the formula is entered, however fast it was typed.
 */
internal class ListKeys {

    /** Enter takes the one of the list. */
    var isPicking = false
        private set

    /** The text has changed: the list is another one, though it may not be shown yet. */
    fun typed() {
        isPicking = false
    }

    /** An arrow or Tab went to one of the list. */
    fun moved() {
        isPicking = true
    }
}
