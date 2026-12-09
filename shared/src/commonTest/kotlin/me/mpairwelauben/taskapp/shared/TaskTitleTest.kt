package me.mpairwelauben.taskapp.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TaskTitleTest {
    @Test
    fun trimsAndCollapsesWhitespace() {
        assertEquals("Buy airtime", TaskTitle.parse("  Buy \t airtime \n")?.value)
    }

    @Test
    fun rejectsBlankTitles() {
        assertNull(TaskTitle.parse("   "))
    }

    @Test
    fun acceptsTheMaximumLengthAndRejectsOneMore() {
        assertEquals(TaskTitle.MAX_LENGTH, TaskTitle.parse("x".repeat(TaskTitle.MAX_LENGTH))?.value?.length)
        assertNull(TaskTitle.parse("x".repeat(TaskTitle.MAX_LENGTH + 1)))
    }
}
