package com.simohypers.limusic.ui.component

import kotlin.test.Test
import kotlin.test.assertEquals

class CodeInviteTest {
    private val pasted = inviteAfter("", " K7QX2M@sync.example.com ", 6)

    @Test
    fun aPastedInviteKeepsItsServerWhenTheFieldReportsItselfAgain() {
        assertEquals("K7QX2M@sync.example.com", pasted)
        assertEquals(pasted, inviteAfter(pasted, "K7QX2M", 6))
        assertEquals(pasted, inviteAfter(pasted, "K7QX2Mx", 6))
    }

    @Test
    fun anotherCodeIsAnotherInvite() {
        assertEquals("K7QX2", inviteAfter(pasted, "K7QX2", 6))
        assertEquals("K7QX2M", inviteAfter("K7QX2", "k7qx2m", 6))
    }
}
