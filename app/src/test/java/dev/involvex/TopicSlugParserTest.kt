package dev.involvex

import dev.involvex.data.repository.TopicSlugParser
import dev.involvex.data.repository.WatchlistImportRouter
import dev.involvex.data.local.SourceType
import dev.involvex.ui.viewmodel.StarsViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopicSlugParserTest {

    @Test
    fun parsesBareSlugHashPrefixAndUrl() {
        assertEquals("compose", TopicSlugParser.parse("compose"))
        assertEquals("android", TopicSlugParser.parse("#Android"))
        assertEquals("cli", TopicSlugParser.parse("topic:cli"))
        assertEquals("react", TopicSlugParser.parse("https://github.com/topics/react"))
        assertEquals("devtools", TopicSlugParser.parse("https://github.com/topics/devtools?q=1"))
    }

    @Test
    fun rejectsInvalidTopicInput() {
        assertNull(TopicSlugParser.parse(""))
        assertNull(TopicSlugParser.parse("owner/repo"))
        assertNull(TopicSlugParser.parse("not a topic"))
    }

    @Test
    fun importRouterSendsTopicRowsToTopicSource() {
        assertEquals(SourceType.TOPIC, WatchlistImportRouter.sourceOf("TOPIC"))
        assertEquals(SourceType.NPM, WatchlistImportRouter.sourceOf("NPM"))
        assertEquals(SourceType.GITHUB, WatchlistImportRouter.sourceOf("GITHUB"))
    }

    @Test
    fun starsViewModeRestoresListsToggle() {
        assertEquals(StarsViewMode.LISTS, StarsViewMode.fromPref("lists"))
        assertEquals(StarsViewMode.STARS, StarsViewMode.fromPref("stars"))
        assertEquals(StarsViewMode.STARS, StarsViewMode.fromPref("unknown"))
    }
}
