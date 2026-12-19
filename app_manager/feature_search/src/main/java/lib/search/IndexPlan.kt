package lib.search

/** When a file last changed and how big it is: if either changes, its text is read again. */
data class Stamp(val modified: Long, val size: Long)

data class FileOnDevice(val path: String, val stamp: Stamp)

/** What the index must read again and forget, comparing it with the files on the device. */
class IndexPlan(val toRead: List<FileOnDevice>, val toForget: List<String>) {

    companion object {

        fun of(indexed: Map<String, Stamp>, onDevice: List<FileOnDevice>): IndexPlan {
            val paths = onDevice.mapTo(HashSet()) { it.path }
            return IndexPlan(
                toRead = onDevice.filter { indexed[it.path] != it.stamp },
                toForget = indexed.keys.filter { it !in paths }.sorted()
            )
        }

        /** Hidden folders and Android's own (apps' data) aren't searched. */
        fun entersFolder(name: String) = !name.startsWith(".") && name != "Android"
    }
}
