package com.bubble.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationTextTest {
    private val maps = "com.google.android.apps.maps"

    @Test fun usesActualDistanceAndCzechManeuver() {
        assertEquals(Navigation("Google Maps", Maneuver.SharpLeft, "250 m"),
            NavigationText.parse(maps, true, listOf("250 m", "Ostře odbočte doleva")))
        assertEquals(Navigation("Waze", Maneuver.Right, "0,4 km"),
            NavigationText.parse("com.waze", true, listOf("Za 0,4 km odbočte doprava")))
    }

    @Test fun usesAnUnavailableStatusForUnrecognizedOrAmbiguousText() {
        assertEquals(Navigation("Google Maps"),
            NavigationText.parse(maps, true, listOf("Center Road", "300 m")))
        assertEquals(Navigation("Google Maps"),
            NavigationText.parse(maps, true, listOf("Turn left in 200 m, then turn right in 500 m")))
        assertNull(NavigationText.parse(maps, false, listOf("Roundabout Cafe - 200 m")))
    }

    @Test fun rejectsUnknownProviderAndDoesNotGuessDistance() {
        assertNull(NavigationText.parse("com.example.unrelated", true, listOf("Turn right in 300 m")))
        assertEquals(Navigation("Mapy.com", Maneuver.Right, null),
            NavigationText.parse("cz.seznam.mapy", true, listOf("Odbočte doprava", "Praha · 24 km")))
    }

}
