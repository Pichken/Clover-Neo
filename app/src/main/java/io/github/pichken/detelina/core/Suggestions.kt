package io.github.pichken.detelina.core

private val word = Regex("""[\p{L}\p{N}][\p{L}\p{N}'-]{3,}""")
private val url = Regex("""https?://\S+""")

// Words that say nothing about the subject of a post
private val common = """about after again also always another anon anyone anything around back because been before being best
    better came come could didn does doesn doing done don't down each even ever every everyone everything find first from
    general getting give going good have here into isn't it's just keep know last least less like little long look made make
    many maybe more most much must need never next only other people post previous really right same should some someone
    something still such sure take than that that's their them then there these they thing things think this those though
    thread through time very want well were what when where which while will with would your you're images image
    screenshot video file""".split(Regex("\\s+")).toSet()

/** Names like 63806e75b1570926 or IMG_20260107 are different for every file. */
private fun random(text: String) = text.count { it.isDigit() } > 3 && text.count { it.isDigit() } * 3 > text.count { it.isLetter() }

/** What a filter for posts like this one could look for, the most specific first. */
fun filterSuggestions(post: Post): List<String> {
    val file = post.media?.name?.substringBeforeLast('.').orEmpty()
    val text = post.subject + " " + url.replace(post.plainText, " ") + " " + file.replace('_', ' ')
    // Numbers are different in every post
    val words = word.findAll(text).map { it.value }.filter { w -> w.any { it.isLetter() } && !random(w) && w.lowercase() !in common }
        .groupingBy { it.lowercase() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(8)

    return listOf(
        post.trip,
        post.name.takeIf { it != "Anonymous" }.orEmpty(),
        post.subject.takeIf { it.length <= 60 }.orEmpty(),
        file.takeIf { name -> name.length in 4..60 && name.count { it.isLetter() } >= 4 && !random(name) }.orEmpty(),
    ).map { it.trim() }.filter { it.isNotEmpty() }.plus(words).distinctBy { it.lowercase() }
}
