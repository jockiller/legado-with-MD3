package io.legado.app.ui.book.readaloud.player

import io.legado.app.domain.model.readaloud.ReadAloudSessionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadAloudPlayerStateResolutionTest {

    @Test
    fun `active line index falls back to first line when position precedes first line`() {
        val lines = listOf(
            ReadAloudTextLineUi(text = "First line", chapterPosition = 12),
            ReadAloudTextLineUi(text = "Second line", chapterPosition = 30),
        )

        assertEquals(0, resolveActiveReadAloudLineIndex(lines, chapterPosition = 0))
        assertEquals(0, resolveActiveReadAloudLineIndex(lines, chapterPosition = 12))
        assertEquals(1, resolveActiveReadAloudLineIndex(lines, chapterPosition = 35))
        assertEquals(-1, resolveActiveReadAloudLineIndex(emptyList(), chapterPosition = 0))
    }

    @Test
    fun `effective progress prefers active playback when running or paused`() {
        val progress = resolveEffectiveReadAloudPlaybackProgress(
            sessionStatus = ReadAloudSessionStatus.Playing,
            playbackPosition = 120,
            playbackLength = 500,
            hasBookSession = true,
            bookSessionPosition = 60,
            readerPosition = 30,
            bookChapterLength = 600,
        )

        assertEquals(EffectiveReadAloudProgress(chapterPosition = 120, chapterLength = 500), progress)
    }

    @Test
    fun `effective progress falls back to book session or reader when idle`() {
        val fromBookSession = resolveEffectiveReadAloudPlaybackProgress(
            sessionStatus = ReadAloudSessionStatus.Idle,
            playbackPosition = 0,
            playbackLength = 0,
            hasBookSession = true,
            bookSessionPosition = 180,
            readerPosition = 40,
            bookChapterLength = 420,
        )
        assertEquals(EffectiveReadAloudProgress(180, 420), fromBookSession)

        val fromReader = resolveEffectiveReadAloudPlaybackProgress(
            sessionStatus = ReadAloudSessionStatus.Idle,
            playbackPosition = 0,
            playbackLength = 0,
            hasBookSession = false,
            bookSessionPosition = 180,
            readerPosition = 90,
            bookChapterLength = 420,
        )
        assertEquals(EffectiveReadAloudProgress(90, 420), fromReader)

        val emptyChapter = resolveEffectiveReadAloudPlaybackProgress(
            sessionStatus = ReadAloudSessionStatus.Idle,
            playbackPosition = 0,
            playbackLength = 0,
            hasBookSession = false,
            bookSessionPosition = 180,
            readerPosition = 90,
            bookChapterLength = 0,
        )
        assertEquals(EffectiveReadAloudProgress(0, 1), emptyChapter)
    }
}
