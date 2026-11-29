package com.bubble.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCalculationTest {
    @Test fun calculatesWithDecimalCommaAndUnicodeOperators() {
        assertEquals("126", BubbleState.calculate("18*7"))
        assertEquals("1.75", BubbleState.calculate("3,5 ÷ 2"))
        assertEquals("-7", BubbleState.calculate("-2 − 5"))
    }

    @Test fun rejectsDivisionByZeroAndUnsupportedExpressions() {
        assertNull(BubbleState.calculate("5 / 0"))
        assertNull(BubbleState.calculate("1+2*3"))
    }
}
