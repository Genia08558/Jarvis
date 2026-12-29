package com.jarvis.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesParseTest {
    @Test fun addsNote() = assertEquals("купить хлеб", NotesParse.add("запиши купить хлеб"))
    @Test fun notANote() = assertNull(NotesParse.add("открой ютуб"))
    @Test fun listsNotes() = assertTrue(NotesParse.isList("мои заметки"))
}
