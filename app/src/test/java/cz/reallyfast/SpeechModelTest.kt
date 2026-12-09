package cz.reallyfast

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechModelTest {
    private fun head(magic: Int, vocab: Int, state: Int): ByteArray =
        ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(magic).putInt(vocab).putInt(1500).putInt(state).array()

    @Test
    fun recognizesMultilingualModels() {
        assertEquals("base", SpeechModel.kind(head(0x67676d6c, 51865, 512)))
        assertEquals("small", SpeechModel.kind(head(0x67676d6c, 51865, 768)))
    }

    @Test
    fun refusesOtherFiles() {
        assertNull(SpeechModel.kind(head(0x04034b50, 51865, 512))) // ZIP
        assertNull(SpeechModel.kind(head(0x67676d6c, 51864, 512))) // jen anglicky
        assertNull(SpeechModel.kind(ByteArray(8)))
    }
}
