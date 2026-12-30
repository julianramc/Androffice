package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import lib.editors.base.engine.Comment
import lib.editors.base.engine.OutlineItem
import lib.editors.base.engine.Statistics
import lib.editors.gbase.nav.OutlineTree
import lib.editors.gbase.nav.readingMinutes
import lib.editors.resources.R as Resources
import java.text.NumberFormat

/**
 * Documents: the chapters as a tree, the bookmarks and the comments, to go to them; above them how
 * long the text is.
 */
internal class DocNavDrawerUi(activity: Activity, scope: CoroutineScope, private val host: Host) : NavDrawer<DocNavDrawerUi.Contents>(
    activity, scope, Resources.string.editors_doc_navigation,
    listOf(Resources.string.editors_nav_chapters, Resources.string.editors_bookmarks, Resources.string.editors_comments)
) {

    data class Contents(val chapters: List<OutlineItem>, val statistics: Statistics?, val bookmarks: List<String>, val comments: List<Comment>, val page: Int, val isEditing: Boolean)

    interface Host {
        suspend fun contents(): Contents?
        fun goTo(chapter: OutlineItem)
        fun askPage()
        fun goToBookmark(name: String)
        fun deleteBookmark(name: String)
        /** Names the place of the cursor. */
        fun addBookmark()
        fun showComment(comment: Comment)
    }

    private val tree = OutlineTree()
    private val counts = LinearLayout(activity).apply {
        background = rounded(12, tint(0x16))
        setPadding(dp(4), dp(8), dp(4), dp(8))
        isVisible = false
    }

    init {
        headerButton(Resources.drawable.ic_editor_page_find, Resources.string.editors_doc_go_to_page) {
            close()
            host.askPage()
        }
        top.addView(counts, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(6) })
    }

    override suspend fun load() = host.contents()

    override fun build(data: Contents) {
        showCounts(data.statistics)
        when (tab) {
            0 -> chapters(data)
            1 -> bookmarks(data)
            else -> comments(data.comments)
        }
    }

    private fun showCounts(statistics: Statistics?) {
        counts.isVisible = statistics != null
        counts.removeAllViews()
        if (statistics == null) return
        val minutes = readingMinutes(statistics.words)
        fun count(name: Int, value: Int, description: String? = null) = counts.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val number = NumberFormat.getInstance().format(value)
            contentDescription = description ?: (activity.getString(name) + ": " + number)
            addView(text(number, 16f, bold = true, color = accent, lines = 1).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(text(activity.getString(name), 11f, lines = 1).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(MATCH, WRAP))
        }, rest())
        count(Resources.string.editors_doc_statistics_words, statistics.words)
        count(Resources.string.editors_doc_statistics_characters, statistics.symbolsWithSpaces)
        // Mobile view has none
        if (statistics.pages >= 0) count(Resources.string.editors_doc_statistics_pages, statistics.pages)
        count(Resources.string.editors_nav_minutes, minutes, activity.getString(Resources.string.editors_nav_minutes_of, minutes))
    }

    private fun chapters(data: Contents) {
        tree.items = data.chapters
        val rows = tree.rows()
        if (rows.isEmpty()) return message(Resources.string.editors_nav_chapters_none)
        val current = tree.current(data.page)?.let { tree.shownFor(it.index) }
        if (rows.any { it.hasChildren }) {
            val isFolded = tree.isAllFolded
            action(if (isFolded) Resources.drawable.ic_editor_unfold else Resources.drawable.ic_editor_fold,
                if (isFolded) Resources.string.editors_nav_unfold_all else Resources.string.editors_nav_fold_all) {
                if (isFolded) tree.unfoldAll() else tree.foldAll()
                rebuild()
            }
        }
        for (row in rows) row({
            close()
            host.goTo(row.item)
        }) {
            if (row.item.index == current) background = rounded(10, tint(0x22))
            setPaddingRelative(dp(12) * row.depth.coerceAtMost(MAX_DEPTH), 0, dp(8), 0)
            if (row.hasChildren) {
                val name = activity.getString(if (row.isFolded) Resources.string.editors_collapsed else Resources.string.editors_expanded)
                addView(iconButton(Resources.drawable.ic_editor_chevron_right, row.item.text + ", " + name) {
                    tree.toggle(row.item.index)
                    rebuild()
                }.apply { rotation = if (!row.isFolded) 90f else if (layoutDirection == LAYOUT_RTL) 180f else 0f })
            } else {
                // As wide as the arrow: a chapter is never left of the one it is in
                addView(View(activity), LinearLayout.LayoutParams(dp(BUTTON_DP), 1))
            }
            addView(text(activity.getString(Resources.string.editors_quick_heading, row.heading), 10f, bold = true, color = accent, lines = 1).apply {
                background = rounded(6, tint(0x18))
                setPadding(dp(5), dp(1), dp(5), dp(1))
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
            addView(text(row.item.text, if (row.heading == 1) 14f else 13f, bold = row.heading == 1), rest())
            if (row.item.page >= 0 && (data.statistics?.pages ?: -1) >= 0) addView(text((row.item.page + 1).toString(), 12f, bold = true, color = accent, lines = 1).apply { setPaddingRelative(dp(8), 0, 0, 0) })
        }
    }

    private fun bookmarks(data: Contents) {
        if (data.isEditing) action(Resources.drawable.ic_editor_place, Resources.string.editors_bookmark_add) {
            close()
            host.addBookmark()
        }
        if (data.bookmarks.isEmpty()) return message(Resources.string.editors_nav_bookmarks_none)
        for (name in data.bookmarks) row({
            close()
            host.goToBookmark(name)
        }) {
            setPaddingRelative(dp(12), 0, 0, 0)
            addView(text(name), rest())
            if (data.isEditing) addView(iconButton(Resources.drawable.ic_editor_delete, activity.getString(Resources.string.editors_rules_delete, name)) { host.deleteBookmark(name) })
        }
    }

    private fun comments(comments: List<Comment>) {
        if (comments.isEmpty()) return message(Resources.string.editors_comments_none)
        for (comment in comments) card(false, {
            close()
            host.showComment(comment)
        }) {
            addView(LinearLayout(activity).apply {
                addView(text(comment.user.ifBlank { activity.getString(Resources.string.editors_comments_unknown) }, 12f, bold = true, lines = 1), rest())
                if (comment.solved) addView(text("✓", 12f, bold = true, color = accent))
            })
            if (comment.quote.isNotBlank()) addView(text("“${comment.quote.trim()}”", 12f).apply { setTypeface(typeface, Typeface.ITALIC) })
            if (comment.text.isNotBlank()) addView(text(comment.text.trim(), 13f, lines = 4))
            val replies = comment.replies.size
            if (replies > 0) addView(text(activity.resources.getQuantityString(Resources.plurals.editors_comments_replies, replies, replies), 12f, color = accent))
        }
    }

    private companion object {
        const val MAX_DEPTH = 5
        const val LAYOUT_RTL = View.LAYOUT_DIRECTION_RTL
    }
}
