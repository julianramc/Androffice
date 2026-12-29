package lib.editors.gbase.sidebar

/**
 * A tool at the side, by its name and picture ([icon], a drawable's id). [isOn]: it is a mark that
 * is on or off, null for the others. After it the tools leave the document in sight unless it [stays].
 */
class SideTool(
    val label: String, val icon: Int, val isOn: Boolean? = null, val isEnabled: Boolean = true, val stays: Boolean = isOn != null, val run: () -> Unit
)

/** Tools that belong together, under their [title]; [isPart]: their names only say something after it ("Columns", "Two"). */
class SideGroup(val title: String, val tools: List<SideTool>, private val isPart: Boolean = false) {

    /** The tool's name where the title isn't seen: read aloud, and in lists of tools. */
    fun nameOf(tool: SideTool): String = if (isPart) "$title: ${tool.label}" else tool.label
}

/** Whether they are the same but for what is on or can be used now: then nothing is built again. */
fun sameTools(a: List<SideGroup>, b: List<SideGroup>): Boolean =
    a.map { group -> group.title to group.tools.map { it.label to it.icon } } == b.map { group -> group.title to group.tools.map { it.label to it.icon } }

/** The groups that have something. */
fun List<SideGroup>.shown(): List<SideGroup> = filter { it.tools.isNotEmpty() }

/** The tools that can be used now, each by its whole name. */
fun List<SideGroup>.usable(): List<Pair<String, SideTool>> = flatMap { group -> group.tools.filter { it.isEnabled }.map { group.nameOf(it) to it } }
