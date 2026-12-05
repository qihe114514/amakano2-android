package cn.amakanotwo.qihe

import org.junit.Assert.assertEquals
import org.junit.Test

class BandProtocolTest {
    @Test
    fun resumeBytesCountsEveryChunkBeforeTheNextFile() {
        val chunks = listOf(
            PackChunk("chapter/a.bin", ByteArray(4_096), append = false, end = false),
            PackChunk("chapter/a.bin", ByteArray(2_000), append = true, end = true),
            PackChunk("chapter/b.bin", ByteArray(1_024), append = false, end = true),
        )

        assertEquals(2, BandProtocol.resumeIndex(chunks, 6_096, "", fallbackIndex = 0))
    }

    @Test
    fun resumePathRestartsThePartialFileAfterCompletedFiles() {
        val chunks = listOf(
            PackChunk("chapter/a.bin", ByteArray(4_096), append = false, end = true),
            PackChunk("chapter/b.bin", ByteArray(4_096), append = false, end = false),
            PackChunk("chapter/b.bin", ByteArray(2_000), append = true, end = true),
        )

        assertEquals(1, BandProtocol.resumeIndex(chunks, 4_096, "chapter/b.bin", fallbackIndex = 0))
    }

    @Test
    fun resumePathFindsTheFirstFileWhenItsByteCursorIsZero() {
        val chunks = listOf(
            PackChunk("chapter/a.bin", ByteArray(2_000), append = false, end = true),
            PackChunk("chapter/b.bin", ByteArray(1_000), append = false, end = true),
        )

        assertEquals(0, BandProtocol.resumeIndex(chunks, 0, "chapter/a.bin", fallbackIndex = 1))
    }
}
