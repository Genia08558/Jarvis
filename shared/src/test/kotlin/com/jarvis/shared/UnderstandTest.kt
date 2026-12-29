package com.jarvis.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class UnderstandTest {
    @Test fun fixesVerb() = assertEquals("включи фонарик", Understand.fix("вруби фонарик"))
    @Test fun keepsCommand() = assertEquals("выключи фонарик", Understand.fix("выключи фонарик"))
}
