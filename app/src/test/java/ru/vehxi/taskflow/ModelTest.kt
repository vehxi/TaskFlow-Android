package ru.vehxi.taskflow

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ModelTest {
    private val draft = TaskInput("Проверить макеты", "", Priority.NORMAL, 2, emptyList())

    @Test fun statusSequence() {
        assertEquals(Status.ACTIVE, Status.NEW.next())
        assertEquals(Status.DONE, Status.ACTIVE.next())
        assertNull(Status.DONE.next())
    }

    @Test fun tagsAreNormalized() {
        assertEquals(listOf("сайт", "афиша", "учебный план"),
            parseTags(" #Сайт, АФИША, , сайт,#Учебный план, "))
        assertTrue(parseTags(" ,, # ").isEmpty())
    }

    @Test fun titleCannotBeBlank() {
        assertThrows(IllegalArgumentException::class.java) { draft.copy(title = "   ").validate() }
    }

    @Test fun inputLengths() {
        draft.copy(title = "а".repeat(120), description = "б".repeat(2000)).validate()
        assertThrows(IllegalArgumentException::class.java) { draft.copy(title = "а".repeat(121)).validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(description = "б".repeat(2001)).validate() }
    }

    @Test fun tagLimits() {
        draft.copy(tags = List(10) { "тег$it" }).validate()
        assertThrows(IllegalArgumentException::class.java) { draft.copy(tags = List(11) { "тег$it" }).validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(tags = listOf("а".repeat(31))).validate() }
    }
}
