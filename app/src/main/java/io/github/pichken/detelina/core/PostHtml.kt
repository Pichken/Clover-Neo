package io.github.pichken.detelina.core

/** Parses the small subset of HTML that 4chan uses in posts. Never throws, unknown tags are ignored. */
object PostHtml {
    private val url = Regex("""https?://[^\s<>"]+""")
    private val attribute = Regex("""([a-zA-Z-]+)\s*=\s*"([^"]*)"""")
    private val threadLink = Regex("""(?:^|/)([a-z0-9]+)/thread/(\d+)[^#]*(?:#p(\d+))?""")
    private val boardLink = Regex("""^(?://boards\.4chan(?:nel)?\.org)?/([a-z0-9]+)/(?:catalog)?$""")

    fun parse(html: String): List<Span> {
        val out = ArrayList<Span>()
        val open = ArrayList<Pair<String, Span>>()
        var style = Span("")
        val text = StringBuilder()

        fun flush() {
            if (text.isEmpty()) return
            addText(out, style, unescape(text.toString()))
            text.clear()
        }

        var i = 0
        while (i < html.length) {
            val c = html[i]
            val end = if (c == '<') html.indexOf('>', i) else -1
            if (end < 0) {
                text.append(c)
                i++
                continue
            }

            val raw = html.substring(i + 1, end)
            i = end + 1
            val closing = raw.startsWith("/")
            val name = raw.trimStart('/').takeWhile { it.isLetterOrDigit() }.lowercase()
            when {
                name == "br" -> text.append('\n')
                name == "wbr" -> Unit
                closing -> {
                    val index = open.indexOfLast { it.first == name }
                    if (index >= 0) {
                        flush()
                        style = open[index].second
                        while (open.size > index) open.removeAt(open.size - 1)
                    }
                }
                !raw.endsWith("/") -> {
                    flush()
                    open.add(name to style)
                    style = opened(name, attributes(raw), style)
                }
            }
        }
        flush()
        return out
    }

    private fun attributes(raw: String) =
        attribute.findAll(raw).associate { it.groupValues[1].lowercase() to unescape(it.groupValues[2]) }

    private fun opened(name: String, attrs: Map<String, String>, style: Span): Span {
        val classes = attrs["class"].orEmpty().split(' ')
        return when (name) {
            "a" -> style.copy(link = link(attrs["href"].orEmpty()))
            "s" -> style.copy(spoiler = true)
            "pre" -> style.copy(code = true)
            "b", "strong" -> style.copy(bold = true)
            "i", "em" -> style.copy(italic = true)
            "span" -> when {
                "quote" in classes -> style.copy(greentext = true)
                "deadlink" in classes -> style.copy(dead = true)
                else -> style
            }
            else -> style
        }
    }

    private fun link(href: String): Link? {
        if (href.startsWith("#p")) {
            return href.drop(2).toLongOrNull()?.let { Link.Quote(null, null, it) }
        }
        thread(href)?.let { return Link.Quote(it.board, it.no, it.postNo ?: it.no) }
        boardLink.find(href)?.let { return Link.BoardLink(it.groupValues[1]) }
        return when {
            href.startsWith("//") -> Link.Url("https:$href")
            href.startsWith("http") -> Link.Url(href)
            else -> null
        }
    }

    /** Reads a link to a thread, null if it is something else. */
    fun thread(href: String): ThreadRef? {
        val external = href.startsWith("http") || href.startsWith("//")
        if (external && !Regex("""^(https?:)?//boards\.4chan(nel)?\.org/""").containsMatchIn(href)) return null
        val match = threadLink.find(href) ?: return null
        val no = match.groupValues[2].toLongOrNull() ?: return null
        return ThreadRef(match.groupValues[1], no, match.groupValues[3].toLongOrNull())
    }

    /** Plain URLs in posts are not links in the HTML. */
    private fun addText(out: MutableList<Span>, style: Span, text: String) {
        if (style.link != null || style.code) {
            out.add(style.copy(text = text))
            return
        }
        var position = 0
        for (match in url.findAll(text)) {
            val value = trimUrl(match.value)
            if (match.range.first > position) out.add(style.copy(text = text.substring(position, match.range.first)))
            out.add(style.copy(text = value, link = Link.Url(value)))
            position = match.range.first + value.length
        }
        if (position < text.length) out.add(style.copy(text = text.substring(position)))
    }

    private fun trimUrl(url: String): String {
        var end = url.length
        while (end > 0) {
            val c = url[end - 1]
            val unbalanced = c == ')' && url.substring(0, end).let { s -> s.count { it == ')' } > s.count { it == '(' } }
            if (c in ".,;:!?'" || unbalanced) end-- else break
        }
        return url.substring(0, end)
    }

    private val entity = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")

    fun unescape(text: String): String {
        if ('&' !in text) return text
        return entity.replace(text) { match ->
            val name = match.groupValues[1]
            val code = when {
                name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)
                name.startsWith("#") -> name.drop(1).toIntOrNull()
                else -> null
            }
            when {
                code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
                name == "amp" -> "&"
                name == "lt" -> "<"
                name == "gt" -> ">"
                name == "quot" -> "\""
                name == "apos" -> "'"
                name == "nbsp" -> " "
                else -> match.value
            }
        }
    }
}
