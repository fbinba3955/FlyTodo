package com.flytodo.android

import com.flytodo.android.core.model.DraftStateMachine
import com.flytodo.android.core.model.DraftStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftStateMachineTest {

    @Test
    fun `validates legal and illegal state transitions`() {
        assertTrue(DraftStateMachine.canTransition(DraftStatus.LOCAL_DRAFT, DraftStatus.QUEUED))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.QUEUED, DraftStatus.UPLOADING))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.UPLOADING, DraftStatus.SYNCED))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.UPLOADING, DraftStatus.FAILED_RETRYABLE))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.UPLOADING, DraftStatus.FAILED_FATAL))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.FAILED_RETRYABLE, DraftStatus.QUEUED))
        assertTrue(DraftStateMachine.canTransition(DraftStatus.FAILED_FATAL, DraftStatus.LOCAL_DRAFT))

        assertFalse(DraftStateMachine.canTransition(DraftStatus.SYNCED, DraftStatus.QUEUED))
        assertFalse(DraftStateMachine.canTransition(DraftStatus.LOCAL_DRAFT, DraftStatus.SYNCED))
    }

    @Test
    fun `classifies http failures accurately for retry vs fatal`() {
        assertEquals(DraftStatus.FAILED_RETRYABLE, DraftStateMachine.classifyHttpFailure(null))
        assertEquals(DraftStatus.FAILED_RETRYABLE, DraftStateMachine.classifyHttpFailure(502))
        assertEquals(DraftStatus.FAILED_RETRYABLE, DraftStateMachine.classifyHttpFailure(429))
        assertEquals(DraftStatus.FAILED_RETRYABLE, DraftStateMachine.classifyHttpFailure(401))

        assertEquals(DraftStatus.FAILED_FATAL, DraftStateMachine.classifyHttpFailure(400))
        assertEquals(DraftStatus.FAILED_FATAL, DraftStateMachine.classifyHttpFailure(403))
        assertEquals(DraftStatus.FAILED_FATAL, DraftStateMachine.classifyHttpFailure(413))
    }

    @Test
    fun `computes capped exponential backoff`() {
        assertEquals(30L, DraftStateMachine.computeNextBackoffSeconds(0))
        assertEquals(60L, DraftStateMachine.computeNextBackoffSeconds(1))
        assertEquals(120L, DraftStateMachine.computeNextBackoffSeconds(2))
        assertEquals(900L, DraftStateMachine.computeNextBackoffSeconds(8))
    }

    @Test
    fun `identifies uploadable statuses`() {
        assertTrue(DraftStateMachine.isUploadable(DraftStatus.QUEUED))
        assertTrue(DraftStateMachine.isUploadable(DraftStatus.FAILED_RETRYABLE))
        assertFalse(DraftStateMachine.isUploadable(DraftStatus.LOCAL_DRAFT))
        assertFalse(DraftStateMachine.isUploadable(DraftStatus.FAILED_FATAL))
        assertFalse(DraftStateMachine.isUploadable(DraftStatus.SYNCED))
    }
}
