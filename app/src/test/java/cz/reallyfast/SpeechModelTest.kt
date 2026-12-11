package cz.reallyfast

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun onlyTheOfferedFilesPass() {
        val base = "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"
        assertTrue(SpeechModel.known(base, 59_707_625L))
        assertTrue(SpeechModel.known("ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb", 190_085_487L))
        assertFalse(SpeechModel.known(base, 59_707_624L))
        assertFalse(SpeechModel.known(base.replace('4', '5'), 59_707_625L))
        assertEquals("000fa0ff", SpeechModel.hex(byteArrayOf(0, 15, -96, -1)))
    }

    @Test
    fun refusesOtherFiles() {
        assertNull(SpeechModel.kind(head(0x04034b50, 51865, 512))) // ZIP
        assertNull(SpeechModel.kind(head(0x67676d6c, 51864, 512))) // jen anglicky
        assertNull(SpeechModel.kind(ByteArray(8)))
    }
}
