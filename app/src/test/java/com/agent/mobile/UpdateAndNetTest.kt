package com.agent.mobile

import android.content.Context
import com.agent.mobile.tools.NewsFeedTool
import com.agent.mobile.tools.WebFetchTool
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 联网相关工具的解析逻辑：不联网，直接喂固定 HTML/RSS。 */
class UpdateAndNetTest {

    private val ctx: Context = org.mockito.Mockito.mock(Context::class.java)

    @Test
    fun rssParsingHandlesCdataAndAtom() = runTest {
        val rss = """
            <rss version="2.0"><channel>
              <item><title><![CDATA[第一条]]></title><link>https://a.example/1</link></item>
              <item><title><![CDATA[第二条 &amp; 更多]]></title><link>https://a.example/2</link></item>
            </channel></rss>
        """.trimIndent()
        val items = NewsFeedTool.parse(rss, 8)
        assertEquals(2, items.size)
        assertEquals("第一条" to "https://a.example/1", items[0])
        assertEquals("第二条 & 更多", items[1].first)
    }

    @Test
    fun rssParsingRespectsLimit() = runTest {
        val rss = (1..10).joinToString("\n") {
            "<item><title>t$it</title><link>u$it</link></item>"
        }
        assertEquals(3, NewsFeedTool.parse(rss, 3).size)
    }

    @Test
    fun atomFeedUsesHref() = runTest {
        val atom = """
            <feed><entry><title>Atom 条目</title><link rel="alternate" href="https://b.example/x"/></entry></feed>
        """.trimIndent()
        val items = NewsFeedTool.parse(atom, 5)
        assertEquals(1, items.size)
        assertEquals("https://b.example/x", items[0].second)
    }

    @Test
    fun htmlToTextStripsTagsAndScripts() = runTest {
        val html = """
            <html><head><style>p{color:red}</style><title>t</title></head>
            <body><h1>标题</h1><p>正文 &amp; 段落</p><script>var a=1</script><br>第二行</body></html>
        """.trimIndent()
        val text = WebFetchTool.toText(html)
        assertTrue(text.contains("标题"))
        assertTrue(text.contains("正文 & 段落"))
        assertTrue(text.contains("第二行"))
        assertTrue(!text.contains("color:red"))
        assertTrue(!text.contains("var a=1"))
    }

    @Test
    fun htmlDecodesNumericEntities() = runTest {
        assertEquals("A©B", WebFetchTool.toText("<p>A&#169;B</p>"))
    }
}
