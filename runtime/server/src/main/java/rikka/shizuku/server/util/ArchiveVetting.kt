package rikka.shizuku.server.util

object ArchiveVetting {

    enum class Type { FILE, DIRECTORY, SYMLINK, HARD_LINK, OTHER }

    class Entry(val name: String, val type: Type)

    fun isSafe(entries: List<Entry>): Boolean {
        val normalized = entries.map { normalize(it.name) ?: return false }
        val links = HashSet<String>()
        entries.forEachIndexed { i, entry ->
            when (entry.type) {
                Type.FILE, Type.DIRECTORY -> Unit
                Type.SYMLINK -> if (normalized[i].isEmpty()) return false else links += normalized[i]
                Type.HARD_LINK, Type.OTHER -> return false
            }
        }
        if (links.isEmpty()) return true

        return normalized.withIndex().none { (i, name) ->
            (name in links && entries[i].type != Type.SYMLINK) || ancestors(name).any { it in links }
        }
    }

    fun isSafe(names: List<String>, verbose: List<String>): Boolean {
        if (names.size != verbose.size) return false
        return isSafe(
            names.mapIndexed { i, name ->
                val line = verbose[i]
                val type = when (line.firstOrNull()) {
                    'd' -> Type.DIRECTORY

                    '-' -> if (" -> " in line || " link to " in line) Type.HARD_LINK else Type.FILE
                    'l' -> Type.SYMLINK
                    else -> Type.OTHER
                }
                Entry(name, type)
            },
        )
    }

    private fun ancestors(name: String): Sequence<String> = sequence {
        var slash = name.indexOf('/')
        while (slash >= 0) {
            yield(name.substring(0, slash))
            slash = name.indexOf('/', slash + 1)
        }
    }

    private fun normalize(name: String): String? {
        if (name.startsWith("/")) return null
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }
}
