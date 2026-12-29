package com.jarvis.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalcTest {
    private fun ask(q: String): String? {
        var out: String? = null
        val handled = Calc.handle(q) { out = it }
        assertTrue(handled, "не распознало: " + q)
        return out
    }

    @Test fun percentOf() = assertEquals("360", ask("15% от 2400"))
    @Test fun percentAdd() = assertEquals("600", ask("прибавь 20% к 500"))
    @Test fun percentDiscount() = assertEquals("700", ask("скидка 30% на 1000"))
}
