package lib.pdftools.unlock

/**
 * What can be done with a PDF opened with the password the user knows. Only the protection that
 * password gives access to is removed: a PDF's limits (printing, copying...) stay unless the
 * password allows everything, which is the author's (owner) password.
 */
enum class UnlockPlan {
    /** It has no password. */
    NOT_PROTECTED,
    /** Saved without any protection. */
    REMOVE_ALL,
    /** Saved without the password to open it, with the author's limits as they were. */
    KEEP_RESTRICTIONS,
    /** It opens without a password but has the author's limits: those need the author's password. */
    NEEDS_OWNER_PASSWORD;

    companion object {
        fun of(encrypted: Boolean, fullAccess: Boolean, needsPasswordToOpen: Boolean): UnlockPlan = when {
            !encrypted -> NOT_PROTECTED
            fullAccess -> REMOVE_ALL
            needsPasswordToOpen -> KEEP_RESTRICTIONS
            else -> NEEDS_OWNER_PASSWORD
        }
    }
}
