package lib.editors.gbase.share

/**
 * The parts of an XML text, each as it was written: what isn't changed is the same after
 * [toString], also its spaces, prefixes and entities. For the well-formed parts of documents.
 */
internal sealed class XmlNode {

    abstract fun write(to: StringBuilder)

    /** Text, a comment, a declaration. */
    class Text(val source: String) : XmlNode() {
        override fun write(to: StringBuilder) {
            to.append(source)
        }
    }

    class Element(val name: String, var start: String, var children: MutableList<XmlNode>, val end: String) : XmlNode() {

        val elements: List<Element> get() = children.filterIsInstance<Element>()

        fun child(name: String): Element? = elements.firstOrNull { it.name == name }

        fun attribute(name: String): String? = Regex("\\s" + Regex.escape(name) + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").find(start)
            ?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } }

        val text: String get() = children.joinToString("") { if (it is Text) it.source else (it as Element).text }

        /** Each of its elements, at any depth, before their own ones. */
        fun walk(visit: (Element) -> Unit) {
            for (element in elements) {
                visit(element)
                element.walk(visit)
            }
        }

        /** Its children, at any depth and the inner ones first, are what [change] gives for them: none, or others. */
        fun replaceInside(change: (Element) -> List<XmlNode>?) {
            val after = ArrayList<XmlNode>(children.size)
            for (child in children) {
                if (child !is Element) after += child
                else {
                    child.replaceInside(change)
                    val other = change(child)
                    if (other == null) after += child else after += other
                }
            }
            children = after
        }

        override fun write(to: StringBuilder) {
            to.append(start)
            children.forEach { it.write(to) }
            to.append(end)
        }
    }

    companion object {

        /** The whole text, as the children of an element without a name. */
        fun parse(xml: String): Element {
            val root = Element("", "", mutableListOf(), "")
            val open = ArrayDeque<Pair<Element, Int>>().apply { add(root to 0) }
            var at = 0
            fun add(node: XmlNode) = open.last().first.children.add(node)
            while (at < xml.length) {
                val tag = xml.indexOf('<', at).let { if (it < 0) xml.length else it }
                if (tag > at) add(Text(xml.substring(at, tag)))
                if (tag == xml.length) break
                val plain = PLAIN.firstOrNull { xml.startsWith(it.first, tag) }
                if (plain != null) {
                    val end = endOf(xml, plain.second, tag)
                    add(Text(xml.substring(tag, end)))
                    at = end
                    continue
                }
                val end = endOfTag(xml, tag)
                val source = xml.substring(tag, end)
                when {
                    source.startsWith("</") -> {
                        val (element, _) = open.removeLast()
                        require(open.isNotEmpty() && element.name == source.substring(2, source.length - 1).trim()) { "not well formed at $tag" }
                        open.last().first.children.add(Element(element.name, element.start, element.children, source))
                    }
                    else -> {
                        val element = Element(source.substring(1).takeWhile { !it.isWhitespace() && it != '/' && it != '>' }, source, mutableListOf(), "")
                        if (source.endsWith("/>")) add(element) else open.addLast(element to tag)
                    }
                }
                at = end
            }
            require(open.size == 1) { "not well formed" }
            return root
        }

        private val PLAIN = listOf("<!--" to "-->", "<![CDATA[" to "]]>", "<?" to "?>", "<!" to ">")

        private fun endOf(xml: String, mark: String, from: Int): Int {
            val end = xml.indexOf(mark, from)
            require(end >= 0) { "not well formed at $from" }
            return end + mark.length
        }

        // An attribute may have a > in it
        private fun endOfTag(xml: String, from: Int): Int {
            var quote = ' '
            for (i in from until xml.length) {
                val char = xml[i]
                when {
                    quote != ' ' -> if (char == quote) quote = ' '
                    char == '"' || char == '\'' -> quote = char
                    char == '>' -> return i + 1
                }
            }
            throw IllegalArgumentException("not well formed at $from")
        }
    }
}

internal fun XmlNode.source(): String = StringBuilder().also(::write).toString()
