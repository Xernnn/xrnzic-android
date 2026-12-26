package com.simohypers.limusic.kotlinytmusicscraper.parser

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChannelIdTest {
    private fun menu(
        header: String,
        row: String,
    ) = Json.parseToJsonElement(
        """{"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
            "sections":[{"multiPageMenuSectionRenderer":{"items":[$row]}}],
            "header":{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"Alex"}]}$header}}}}}}]}""",
    )

    private fun row(id: String) = """{"compactLinkRenderer":{"navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}}}"""

    @Test
    fun theHeaderComesFirst() {
        assertEquals("UCheader", menu(""","serviceEndpoint":{"browseEndpoint":{"browseId":"UCheader"}}""", row("UCrow")).accountChannelId())
    }

    @Test
    fun elseTheChannelRow() {
        assertEquals("UCrow", menu("", row("FEmusic_history") + "," + row("UCrow")).accountChannelId())
    }

    @Test
    fun noneIsNotKnown() {
        assertNull(menu("", row("FEmusic_history")).accountChannelId())
    }
}
