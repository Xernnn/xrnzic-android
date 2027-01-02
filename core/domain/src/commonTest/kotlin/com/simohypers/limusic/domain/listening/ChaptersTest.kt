package com.simohypers.limusic.domain.listening

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class ChaptersTest {
    private val sample = Json.parseToJsonElement(File("../../docs/xrnzic/chapters-sample.json").readText()).jsonObject

    private fun cases(name: String) = sample.getValue(name).jsonArray.map { it.jsonObject }

    @Test
    fun `chapters are read as the laptop app reads them`() =
        cases("read").forEach { case ->
            val want =
                case.getValue("chapters").jsonArray.map {
                    Chapter(it.jsonObject.getValue("at").jsonPrimitive.int, it.jsonObject.getValue("title").jsonPrimitive.content)
                }
            assertEquals(want, chaptersIn(case.getValue("text").jsonPrimitive.content, case.getValue("length").jsonPrimitive.int), "$case")
        }

    @Test
    fun `times stand alone`() =
        cases("times").forEach { case ->
            val want = case.getValue("at").jsonArray.map { it.jsonPrimitive.int }
            assertEquals(want, timesIn(case.getValue("text").jsonPrimitive.content, case.getValue("length").jsonPrimitive.int).map { it.second }, "$case")
        }

    @Test
    fun `nothing is read before the length is known`() = assertEquals(emptyList(), chaptersIn("0:00 a\n1:00 b\n2:00 c", 0))

    @Test
    fun `a place is in the chapter begun last`() {
        val list = listOf(0, 60, 300).map { Chapter(it, "") }
        assertEquals(listOf(0, 0, 1, 2), listOf(0.0, 59.9, 60.0, 9999.0).map(list::at))
        assertEquals(-1, emptyList<Chapter>().at(5.0))
    }

    @Test
    fun `a chapter ends where the next begins`() {
        val list = listOf(0, 60, 300).map { Chapter(it, "") }
        assertEquals(listOf(60.0, 300.0, 400.0), list.indices.map { list.end(it, 400.0) })
        assertEquals(listOf(0f, 0.25f, 1f), listOf(0.0, 120.0, 999.0).map { list.heard(1, it, 400.0) })
        // The player says a shorter length than the chapters run.
        assertEquals(300.0 to 0f, list.end(2, 200.0) to list.heard(2, 310.0, 200.0))
    }
}
