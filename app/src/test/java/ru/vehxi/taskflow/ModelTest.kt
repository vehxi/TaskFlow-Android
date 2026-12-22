package ru.vehxi.taskflow

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ModelTest {
    private val draft = TaskInput("Проверить макеты", "", Priority.NORMAL, 2, emptyList())
    private val due = LocalDate.of(2026, 12, 31)

    @Test fun plannedDatesArePairedAndOrdered() {
        draft.copy(startDate = due, deadline = due).validate()
        draft.copy(startDate = due, deadline = due.plusDays(1)).validate()
        for (invalid in listOf(
            draft.copy(startDate = null), draft.copy(deadline = null),
            draft.copy(startDate = due, deadline = due.minusDays(1))
        )) assertThrows(IllegalArgumentException::class.java) { invalid.validate() }
    }

    @Test fun overdueStartsAfterTheDeadline() {
        for (status in listOf(Status.NEW, Status.ACTIVE)) {
            val task = Task(1, draft.copy(startDate = due, deadline = due), "Анна", status, null)
            assertFalse(task.isOverdue(due.minusDays(1)))
            assertFalse(task.isOverdue(due))
            assertTrue(task.isOverdue(due.plusDays(1)))
            assertFalse(task.copy(status = Status.DONE, completedAt = 1L).isOverdue(due.plusDays(1)))
        }
    }

    @Test fun legacyTasksWithoutDatesAreNotOverdue() {
        val input = draft.copy(startDate = null, deadline = null)
        input.validate()
        assertFalse(Task(1, input, "Анна", Status.NEW, null).isOverdue(due))
    }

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

    @Test fun normalizedTagsFitLimits() {
        val tags = parseTags(List(12) { if (it % 2 == 0) "#Макет" else "макет" }.joinToString())
        assertEquals(listOf("макет"), tags)
        assertNull(tagError(tags))
        assertNull(tagError(listOf("я".repeat(30))))
    }

    @Test fun malformedTagsCannotBypassTheEditor() {
        for (invalid in listOf("", "   ", "а,б")) {
            assertThrows(IllegalArgumentException::class.java) {
                draft.copy(tags = listOf(invalid)).validate()
            }
        }
    }
}
