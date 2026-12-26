package af.shizuku.manager.home.changelog

data class SplitChange(
    val headline: String,
    val detail: String?,
)

object ChangeSplitter {

    private val BOLD_LEAD = Regex("""^\*\*(.+?)\*\*\s*(?:[—–:]|-{1,2})?\s*(.*)$""", RegexOption.DOT_MATCHES_ALL)

    fun split(text: String): SplitChange {
        val t = text.trim()
        val m = BOLD_LEAD.matchEntire(t)
        if (m != null) {
            val detail = m.groupValues[2].trim().ifEmpty { null }
            return SplitChange(m.groupValues[1].trim(), detail)
        }
        return SplitChange(t, null)
    }

    fun plainHeadline(text: String): String =
        split(text).headline.replace("`", "").replace(Regex("""\[([^]]+)]\([^)]*\)"""), "$1")
}
