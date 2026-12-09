package me.mpairwelauben.taskapp.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConflictsTest {
    private val server = Task(id = "a", title = "From web", updatedAt = 50, version = 4)

    @Test
    fun pushAppliesWhenServerHasNoCopy() {
        assertNull(Conflicts.blockingCopy(current = null, baseVersion = 0))
    }

    @Test
    fun pushAppliesWhenBasedOnTheStoredVersion() {
        assertNull(Conflicts.blockingCopy(current = server, baseVersion = 4))
    }

    @Test
    fun stalePushIsBlockedByTheStoredCopy() {
        assertEquals(server, Conflicts.blockingCopy(current = server, baseVersion = 3))
    }

    @Test
    fun newerLocalEditWinsAndIsRebasedOnTheServerVersion() {
        val local = Task(id = "a", title = "From phone", updatedAt = 90, version = 3)
        assertEquals(Resolution.KeepLocal(local.copy(version = 4)), Conflicts.resolve(local, server))
    }

    @Test
    fun olderLocalEditLosesToTheServer() {
        val local = Task(id = "a", title = "From phone", updatedAt = 20, version = 3)
        assertEquals(Resolution.TakeServer(server), Conflicts.resolve(local, server))
    }

    @Test
    fun tieGoesToTheServerSoRetriesConverge() {
        val local = server.copy(version = 0)
        assertEquals(Resolution.TakeServer(server), Conflicts.resolve(local, server))
    }
}
