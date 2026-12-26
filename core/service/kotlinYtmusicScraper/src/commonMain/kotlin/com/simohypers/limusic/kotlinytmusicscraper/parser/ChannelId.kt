package com.simohypers.limusic.kotlinytmusicscraper.parser

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The signed-in account's channel, from an `account/account_menu` answer: the first `UC…` in its
 * header, else anywhere (the "Your channel" row). Laptop xrnzic looks in the same order.
 */
internal fun JsonElement.accountChannelId(): String? = findAll("activeAccountHeaderRenderer").firstNotNullOfOrNull { it.firstChannel() } ?: firstChannel()

private fun JsonElement.firstChannel(): String? =
    findAll("browseId").firstNotNullOfOrNull { id -> (id as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("UC") } }
