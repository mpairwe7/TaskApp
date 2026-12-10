package me.mpairwelauben.taskapp.sync

import androidx.work.WorkInfo
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class SyncWarningTest {
    @Test
    fun `warns while waiting to retry and while retrying again, after three failures`() {
        assertTrue(SyncWorker.keepsFailing(WorkInfo.State.ENQUEUED, attempts = 3))
        assertTrue(SyncWorker.keepsFailing(WorkInfo.State.RUNNING, attempts = 3), "a slow retry doesn't hide the warning")
    }

    @Test
    fun `stays quiet for the first failures and clears once the work finishes`() {
        assertFalse(SyncWorker.keepsFailing(WorkInfo.State.ENQUEUED, attempts = 2))
        assertFalse(SyncWorker.keepsFailing(WorkInfo.State.SUCCEEDED, attempts = 5))
    }
}
