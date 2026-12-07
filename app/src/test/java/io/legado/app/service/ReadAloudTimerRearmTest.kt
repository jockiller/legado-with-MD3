package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadAloudTimerRearmTest {

    @Test
    fun manualPauseWithoutTimerExpiryDoesNotRearmOnResume() {
        val tracker = ReadAloudTimerRearmTracker()

        assertFalse(tracker.consumeOnPlaybackResume())
    }

    @Test
    fun timerExpiryPauseRearmsOnceOnNextResume() {
        val tracker = ReadAloudTimerRearmTracker()

        tracker.markPausedByTimerExpiry()

        assertTrue(tracker.consumeOnPlaybackResume())
        assertFalse(tracker.consumeOnPlaybackResume())
    }

    @Test
    fun manualTimerEditWhilePausedCancelsPendingRearm() {
        val tracker = ReadAloudTimerRearmTracker()

        tracker.markPausedByTimerExpiry()
        tracker.clear()

        assertFalse(tracker.consumeOnPlaybackResume())
    }

    @Test
    fun exhaustedChapterQuotaClearsToNullAndAllowsNextChapterAdvance() {
        val exhaustedDecision = decideChapterCompletion(
            durChapterIndex = 5,
            finishedChapterIndex = 5,
            finishChapterAtIndex = NO_FINISH_CHAPTER,
            chapterQuota = 1,
        )
        assertEquals(ChapterCompletionAction.STOP, exhaustedDecision.action)
        assertEquals(0, exhaustedDecision.remainingChapters)

        val nextQuota = activeChapterQuotaAfter(exhaustedDecision.remainingChapters!!)
        assertNull(nextQuota)
        assertEquals(2, activeChapterQuotaAfter(2))

        val resumedChapterDecision = decideChapterCompletion(
            durChapterIndex = 6,
            finishedChapterIndex = 6,
            finishChapterAtIndex = NO_FINISH_CHAPTER,
            chapterQuota = nextQuota,
        )
        assertEquals(ChapterCompletionAction.ADVANCE, resumedChapterDecision.action)
    }
}
