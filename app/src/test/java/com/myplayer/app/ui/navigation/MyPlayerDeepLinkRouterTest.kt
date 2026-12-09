package com.myplayer.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyPlayerDeepLinkRouterTest {

    @Test
    fun parseDeepLink_preservesCaseInRawSegmentsAndDecodesQueries() {
        val parsed = MyPlayerDeepLinkRouter.parseDeepLink(
            "myplayer://play/dQw4w9WgXcQ?title=Never%20Gonna&artist=Rick%20Astley"
        )!!
        assertEquals("play", parsed.host)
        assertEquals("dQw4w9WgXcQ", parsed.rawSeg1)
        assertEquals("dqw4w9wgxcq", parsed.seg1)
        assertEquals("Never Gonna", parsed.query("title"))
        assertEquals("Rick Astley", parsed.query("artist"))
    }

    @Test
    fun parseDeepLink_rejectsNonMyPlayerSchemes() {
        assertNull(MyPlayerDeepLinkRouter.parseDeepLink("https://example.com/home"))
        assertFalse(MyPlayerDeepLinkRouter.isInternalDeepLink("https://example.com/home"))
        assertTrue(MyPlayerDeepLinkRouter.isInternalDeepLink("  MYPLAYER://lyrics/english "))
    }

    @Test
    fun parseDeepLink_parsesSearchAndSyncPlayJoinSegments() {
        val search = MyPlayerDeepLinkRouter.parseDeepLink("myplayer://search?q=Arijit%20Singh")!!
        assertEquals("search", search.host)
        assertEquals("Arijit Singh", search.query("q"))

        val join = MyPlayerDeepLinkRouter.parseDeepLink("myplayer://syncplay/join/AB12CD")!!
        assertEquals("syncplay", join.host)
        assertEquals("join", join.seg1)
        assertEquals("AB12CD", join.rawSeg2)
    }

    @Test
    fun dispatchAndConsume_clearsPendingDeepLink() {
        MyPlayerDeepLinkRouter.consume()
        MyPlayerDeepLinkRouter.dispatch("  myplayer://update  ")
        assertEquals("myplayer://update", MyPlayerDeepLinkRouter.consume())
        assertNull(MyPlayerDeepLinkRouter.consume())
    }
}
