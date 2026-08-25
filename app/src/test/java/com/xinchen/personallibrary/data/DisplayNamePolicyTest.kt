package com.xinchen.personallibrary.data

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayNamePolicyTest {
    @Test
    fun blankNameFallsBackToDefault() {
        assertEquals("新晨", DisplayNamePolicy.normalize("  \n "))
    }

    @Test
    fun nameIsTrimmedFlattenedAndBounded() {
        assertEquals("小 林", DisplayNamePolicy.normalize("  小\n林  "))
        assertEquals(20, DisplayNamePolicy.normalize("二".repeat(30)).length)
    }

    @Test
    fun greetingUsesChosenName() {
        val greeting = GreetingTemplatePool.render("小林", now = LocalTime.of(9, 0), date = LocalDate.of(2026, 8, 25))

        assertEquals(true, greeting.contains("小林"))
        assertEquals(false, greeting.contains("新晨"))
    }
}
