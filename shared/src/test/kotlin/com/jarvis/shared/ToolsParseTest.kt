package com.jarvis.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ToolsParseTest {
    @Test fun timerMinutes() = assertEquals(300, ToolsParse.timerSeconds("таймер на 5 минут"))
    @Test fun timerHours() = assertEquals(7200, ToolsParse.timerSeconds("таймер 2 часа"))
    @Test fun alarmMorning() = assertEquals(Pair(7, 0), ToolsParse.alarmTime("будильник на 7 утра"))
    @Test fun alarmEvening() = assertEquals(Pair(20, 0), ToolsParse.alarmTime("будильник 8 вечера"))
    @Test fun randomBadRange() = assertNull(ToolsParse.randomRange("случайное число от 5 до 1"))
    @Test fun chooseTwo() = assertEquals(listOf("чай", "кофе"), ToolsParse.choose("выбери чай или кофе"))
    @Test fun dollar() = assertEquals("USD", ToolsParse.currencyCode("курс доллара"))
    @Test fun pound() = assertEquals("GBP", ToolsParse.currencyCode("курс фунта"))
}
