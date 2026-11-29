package com.bubble.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionPlanTest {
    @Test fun parsesCzechAndEnglishInOrder() {
        assertEquals(listOf(ActionStep.Timer(5), ActionStep.Note("Nákup"), ActionStep.Open("Mapy")),
            parseActionPlan("timer 5\n\npoznámka Nákup\notevři Mapy\n"))
    }

    @Test fun rejectsUnsupportedActionsAndInvalidTimer() {
        assertNull(parseActionPlan("send hello"))
        assertNull(parseActionPlan("timer 181"))
        assertNull(parseActionPlan("calendar"))
    }

    @Test fun externalActionCanOnlyBeLast() {
        assertNull(parseActionPlan("otevři Mapy\ntimer 2"))
        assertEquals(listOf(ActionStep.Calendar("Výlet")), parseActionPlan("kalendář Výlet"))
    }
}
