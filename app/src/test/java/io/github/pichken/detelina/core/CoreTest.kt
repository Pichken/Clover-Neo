package io.github.pichken.detelina.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private val json = """{"posts":[
        {"no":100,"resto":0,"time":1,"name":"Anonymous","sub":"Tom &amp; Jerry","com":"prvi","tim":11,"ext":".jpg","filename":"a","w":10,"h":20,"fsize":5},
        {"no":101,"resto":100,"time":2,"name":"Anonymous","com":"<a href=\"#p100\" class=\"quotelink\">&gt;&gt;100</a><br>volim KPOP","tim":12,"ext":".webm","filename":"b"},
        {"no":102,"resto":100,"time":3,"com":"<span class=\"quote\">&gt;kaze</span><br><s>tajna</s>","tim":13,"ext":".png","filename":"kpop slika"},
        {"no":103,"resto":100,"time":4,"com":"<a href=\"#p101\" class=\"quotelink\">&gt;&gt;101</a>","tim":14,"ext":".gif","filename":"c"},
        {"no":104,"resto":100,"time":5,"filedeleted":1,"tim":15,"ext":".gif","filename":"d"}]}"""
    private val posts = FourChan.parseThread("g", json)

    private fun items(vararg filters: Filter) = buildItems(posts, FilterEngine(filters.toList()), true)

    @Test fun thread() {
        assertEquals(5, posts.size)
        assertEquals("Tom & Jerry", posts[0].subject)
        assertTrue(posts[0].isOp)
        assertEquals(100L, posts[1].threadNo)
        assertEquals("https://i.4cdn.org/g/12.webm", posts[1].media!!.url)
        assertEquals("https://i.4cdn.org/g/12s.jpg", posts[1].media!!.thumbUrl)
        assertTrue(posts[1].media!!.isVideo)
        assertNull(posts[4].media)
        assertEquals(setOf(100L), posts[1].quotes)
        assertEquals(">>100\nvolim KPOP", posts[1].plainText)
    }

    @Test fun hiddenPostsAreNotInTheGallery() {
        val items = items(Filter("kpop"))
        assertEquals(5, items.size)
        assertEquals(listOf(100L, 103L), galleryPosts(items, emptySet()).map { it.no })
        assertEquals(listOf(100L, 102L, 103L), galleryPosts(items, setOf(102L)).map { it.no })
    }

    @Test fun removedPosts() {
        val items = items(Filter("kpop"), Filter("KPOP", action = FilterAction.REMOVE))
        assertEquals(listOf(100L, 103L, 104L), items.map { it.post.no })
        assertEquals(emptyList<Long>(), items[0].repliedBy)
        assertEquals(listOf(101L), items()[0].repliedBy)
    }

    @Test fun filterOptions() {
        assertTrue(items(Filter("kpop", boards = setOf("mu"))).none { it.hidden })
        assertTrue(items(Filter("kpop", enabled = false)).none { it.hidden })
        assertTrue(items(Filter("k(pop", regex = true)).none { it.hidden })
        assertTrue(items(Filter("", regex = true)).none { it.hidden })
        assertEquals(2, items(Filter("^volim|k.op", regex = true)).count { it.hidden })
        assertTrue(items(Filter("k.op")).none { it.hidden })
        // The first post of an open thread is never filtered, in the catalog it is
        assertNull(items(Filter("jerry", action = FilterAction.REMOVE))[0].verdict)
        assertTrue(buildItems(posts.take(1), FilterEngine(listOf(Filter("jerry"))), false)[0].hidden)
    }

    @Test fun html() {
        val spans = PostHtml.parse("a<b>b<i>c</b>d &lt;x&gt; <span class=\"quote\">&gt;q <s>r</s></span> 1 < 2")
        assertEquals("abcd <x> >q r 1 < 2", spans.joinToString("") { it.text })
        assertTrue(spans[2].bold && spans[2].italic && !spans[3].bold)
        assertTrue(spans.first { it.text == "r" }.let { it.spoiler && it.greentext })
        assertEquals("a\n", PostHtml.parse("a<br/>")[0].text)
        assertEquals("nedovršen <a", PostHtml.parse("nedovršen <a")[0].text)
        assertEquals("&nista; ' \uD83D\uDE00", PostHtml.unescape("&nista; &#039; &#x1F600;"))
    }

    @Test fun links() {
        val spans = PostHtml.parse("(https://e.org/a_(b)), <a href=\"/v/thread/5#p6\">x</a> <a href=\"//boards.4chan.org/g/\">y</a>")
        assertEquals(Link.Url("https://e.org/a_(b)"), spans[1].link)
        assertEquals(Link.Quote("v", 5, 6), spans.first { it.text == "x" }.link)
        assertEquals(Link.BoardLink("g"), spans.first { it.text == "y" }.link)
        assertEquals("https://e.org/ab", PostHtml.parse("https://e.org/a<wbr>b")[0].text)
        assertEquals(ThreadRef("g", 7, 8), PostHtml.thread("https://boards.4chan.org/g/thread/7/ime-teme#p8"))
        assertNull(PostHtml.thread("https://example.com/g/thread/7"))
    }

    @Test fun boardsAndCatalog() {
        val boards = FourChan.parseBoards("""{"boards":[{"board":"g","title":"Tech","ws_board":1},{"board":"b","title":"R","ws_board":0}]}""")
        assertEquals(listOf(false, true), boards.map { it.nsfw })
        val catalog = FourChan.parseCatalog("g", """[{"page":1,"threads":[{"no":1,"resto":0,"time":1,"replies":2,"sticky":1},{"no":2,"time":5,"replies":9}]},{"page":2,"threads":[{"no":3,"time":9}]}]""")
        val items = buildItems(catalog, FilterEngine(emptyList()), false)
        assertEquals(listOf(1L, 2L, 3L), items.sorted(Sort.BUMP).map { it.post.no })
        assertEquals(listOf(1L, 3L, 2L), items.sorted(Sort.NEWEST).map { it.post.no })
        assertEquals(listOf(1L, 2L, 3L), items.sorted(Sort.REPLIES).map { it.post.no })
    }

    @Test fun watching() {
        val watched = Watched("g", 100, "t", null, 101)
        assertEquals(3, watched.updated(posts).unread)
        assertTrue(watched.updated(null).dead)
        val seen = watched.updated(posts).seen(posts)
        assertEquals(0, seen.unread)
        assertEquals(104L, seen.notified)
    }

    @Test fun saved() {
        val filters = listOf(Filter("a\"b", true, FilterAction.REMOVE, setOf("g"), false), Filter("x"))
        assertEquals(filters, Saved.filtersFromJson(Saved.filtersToJson(filters)))
        val watched = listOf(Watched("g", 1, "š", null, 3, 4, true, 5), Watched("v", 2, "", "u", 3))
        assertEquals(watched, Saved.watchedFromJson(Saved.watchedToJson(watched)))
        assertEquals(emptyList<Filter>(), Saved.filtersFromJson("pokvareno"))
        assertEquals(1, Saved.filtersFromJson("""[{"pattern":"a","action":"NEMA"},{"pattern":"b","action":"HIDE"}]""").size)
    }

    @Test fun savedMaps() {
        val map = mapOf("wsg" to "WALL", "g" to "LIST")
        assertEquals(map, Saved.mapFromText(Saved.mapToText(map)))
        assertEquals(listOf("wsg", "g"), Saved.mapFromText(Saved.mapToText(map)).keys.toList())
        assertEquals(emptyMap<String, String>(), Saved.mapFromText(""))
        assertEquals(mapOf("a" to "1"), Saved.mapFromText("a=1,=2,c,d=,e=f=g"))
    }

    @Test fun reading() {
        assertEquals(mapOf("a" to 1L, "b" to 5L), mapOf("b" to 3L, "a" to 1L).withRead("b", 5, 3))
        assertEquals(mapOf("b" to 3L, "c" to 9L), mapOf("a" to 1L, "b" to 3L).withRead("c", 9, 2))
        // Scrolling back up doesn't make posts unread
        assertEquals(mapOf("a" to 7L), mapOf("a" to 7L).withRead("a", 2, 3))
        assertEquals(2, firstUnread(listOf(1, 2, 3, 4), 2))
        assertEquals(-1, firstUnread(listOf(1, 2), 2))
        assertEquals(-1, firstUnread(listOf(1, 2), null))
        assertEquals(-1, firstUnread(listOf(3, 4), 2))
    }

    @Test fun suggestions() {
        val post = posts[2]
        assertEquals(listOf("kpop slika", "kaze", "tajna", "kpop", "slika"), filterSuggestions(post))
        // Every suggestion has to find the post it came from
        for (p in posts) for (text in filterSuggestions(p)) {
            assertTrue(FilterEngine(listOf(Filter(text))).check(p) != null)
        }
        val plain = post.copy(name = "Anonymous", html = "this is https://e.org/something 12345678 with", media = null)
        assertEquals(emptyList<String>(), filterSuggestions(plain))
        for (name in listOf("63806e75b1570926e52054d5a6af9c1b.jpg", "IMG_20260107_165604165.jpg", "1771850891466822.png")) {
            assertEquals(emptyList<String>(), filterSuggestions(plain.copy(media = post.media!!.copy(name = name))))
        }
        assertEquals("windows 95", filterSuggestions(plain.copy(media = post.media!!.copy(name = "windows 95.png")))[0])
        assertEquals(listOf("!abc", "Pera"), filterSuggestions(plain.copy(name = "Pera", trip = "!abc")))
    }

    @Test fun apks() {
        val directory = java.nio.file.Files.createTempDirectory("apk").toFile()
        fun zip(vararg names: String) = java.io.File.createTempFile("test", null, directory).also { file ->
            java.util.zip.ZipOutputStream(file.outputStream()).use { out ->
                for (name in names) {
                    out.putNextEntry(java.util.zip.ZipEntry(name))
                    out.write(name.toByteArray())
                }
            }
        }
        val apk = zip("classes.dex", "AndroidManifest.xml", "assets/x.apk")
        assertEquals(listOf(apk), findApks(apk, directory))
        val found = findApks(zip("a.txt", "../Detelina.apk"), directory)
        assertEquals(listOf("../Detelina.apk"), found.map { it.readText() })
        assertEquals(directory, found[0].parentFile)
        assertEquals(emptyList<java.io.File>(), findApks(zip("a.txt"), directory))
        val text = java.io.File(directory, "t").apply { writeText("nije zip") }
        assertEquals(emptyList<java.io.File>(), findApks(text, directory))
    }
}
