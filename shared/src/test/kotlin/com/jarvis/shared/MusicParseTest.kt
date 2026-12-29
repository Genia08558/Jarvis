package com.jarvis.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicParseTest {
    @Test fun cleansTitle() = assertEquals("дождя", MusicParse.clean("найди у меня в телефоне музыку дождя"))
    @Test fun whereIsPhone() = assertEquals("phone", MusicParse.where("на телефоне"))
    @Test fun whereIsWeb() = assertEquals("web", MusicParse.where("в интернете"))
    @Test fun whereUnknown() = assertNull(MusicParse.where("включи музыку"))
    @Test fun detectsRequest() = assertTrue(MusicParse.isMusicRequest("открой музыку"))
    @Test fun ignoresOtherOpen() = assertFalse(MusicParse.isMusicRequest("открой ютуб"))
}
