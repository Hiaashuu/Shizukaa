package af.shizuku.manager.utils

object TelemetryScrubber {
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")

    private val ipv6Full = Regex("""\b(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}\b""")
    private val ipv6Compressed =
        Regex("""(?<![\w:])(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,6})?::(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,6})?(?![\w:])""")
    private val mac = Regex("""\b(?:[0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2}\b""")
    private val ssid = Regex("""(?i)(ssid[=:\s]+)("[^"]*"|\S+)""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")

    const val MAX_LENGTH = 2000

    fun scrub(
        input: String?,
        maxLength: Int = MAX_LENGTH,
    ): String? {
        if (input.isNullOrEmpty()) return input
        val text = if (input.length > maxLength) input.take(maxLength) + "…" else input

        if (text.none { it.isDigit() || it == '@' || it == ':' || it == '-' } && !text.contains("ssid", ignoreCase = true)) return text
        return text
            .replace(email, "<email>")
            .replace(mac, "<mac>")
            .replace(ipv4, "<ip>")
            .replace(ipv6Full, "<ip>")
            .replace(ipv6Compressed) { if (it.value == "::") it.value else "<ip>" }
            .replace(ssid) { it.groupValues[1] + "<ssid>" }
    }
}
