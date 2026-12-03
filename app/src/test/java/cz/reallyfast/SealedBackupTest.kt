package cz.reallyfast

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sifrovani casti zalohy (makra, pripnute polozky, slovnik, zaznam tahu): kulata cesta, spatne heslo, poskozeni, zbytek zalohy zustava ctivy. */
class SealedBackupTest {
    private val pw = "spravne-heslo".toCharArray()

    private fun sample(): String = JSONObject()
        .put("app", "reallyFAST")
        .put("version", 2)
        .put("settings", JSONObject().put("theme", "dark"))
        .put("macros", JSONArray().put(JSONObject().put("id", 1).put("name", "Adresa").put("text", "Ulice 1, Praha")))
        .put("pinned_clips", JSONArray().put("tajny text"))
        .put("corrections", JSONArray().put(JSONObject().put("bad", "preklep").put("good", "oprava")))
        .put("user", JSONObject().put("words", JSONArray().put(JSONObject().put("word", "mojeslovo"))))
        .put("swipe_log", JSONArray().put(JSONObject().put("word", "tazene")))
        .put("voice", JSONArray())
        .toString()

    @Test
    fun roundTripRestoresMacrosAndPinnedClips() {
        val sealed = SealedBackup.seal(sample(), pw)
        val back = JSONObject(SealedBackup.open(sealed, pw)!!)
        assertFalse(back.has(SealedBackup.FIELD))
        assertEquals("Ulice 1, Praha", back.getJSONArray("macros").getJSONObject(0).getString("text"))
        assertEquals("tajny text", back.getJSONArray("pinned_clips").getString(0))
        assertEquals("dark", back.getJSONObject("settings").getString("theme"))
    }

    @Test
    fun sealedFileHidesSecretsButKeepsTheRestReadable() {
        val sealed = SealedBackup.seal(sample(), pw)
        assertFalse(sealed.contains("Ulice 1"))
        assertFalse(sealed.contains("tajny text"))
        assertFalse(sealed.contains("\"macros\""))
        assertFalse(sealed.contains("\"pinned_clips\""))
        assertTrue(sealed.contains("\"theme\":\"dark\""))
        assertTrue(SealedBackup.hasSealed(sealed))
        assertFalse(SealedBackup.hasSealed(sample()))
    }

    @Test
    fun dictionaryCorrectionsAndSwipeLogAreSealedToo() {
        val sealed = SealedBackup.seal(sample(), pw)
        for (secret in listOf("mojeslovo", "preklep", "tazene")) assertFalse(sealed.contains(secret))
        val back = JSONObject(SealedBackup.open(sealed, pw)!!)
        assertEquals("mojeslovo", back.getJSONObject("user").getJSONArray("words").getJSONObject(0).getString("word"))
        assertEquals("preklep", back.getJSONArray("corrections").getJSONObject(0).getString("bad"))
        assertEquals("tazene", back.getJSONArray("swipe_log").getJSONObject(0).getString("word"))
        // samotny slovnik staci k tomu, aby se sifrovani nabidlo; prazdny ne
        assertTrue(SealedBackup.hasSealable("""{"user":{"version":1,"words":[{"word":"a"}]}}"""))
        assertFalse(SealedBackup.hasSealable("""{"user":{"version":1,"words":[],"bigrams":[]},"swipe_log":[]}"""))
    }

    @Test
    fun wrongPasswordAndTamperingFail() {
        val sealed = SealedBackup.seal(sample(), pw)
        assertNull(SealedBackup.open(sealed, "jine-heslo-12".toCharArray()))
        val o = JSONObject(sealed)
        val data = o.getJSONObject(SealedBackup.FIELD).getString("data")
        // zmena jednoho znaku v sifrovanych datech (GCM ji pozna)
        val flipped = (if (data[4] == 'A') 'B' else 'A').toString()
        o.getJSONObject(SealedBackup.FIELD).put("data", data.substring(0, 4) + flipped + data.substring(5))
        assertNull(SealedBackup.open(o.toString(), pw))
    }

    @Test
    fun maliciousParametersAndGarbageAreRejected() {
        val o = JSONObject(SealedBackup.seal(sample(), pw))
        o.getJSONObject(SealedBackup.FIELD).put("iter", 2_000_000_000)
        assertNull(SealedBackup.open(o.toString(), pw))
        assertNull(SealedBackup.open("neni json", pw))
        assertNull(SealedBackup.open("{}", pw))
    }

    @Test
    fun shortPasswordIsRefusedAndSealableDetection() {
        val r = runCatching { SealedBackup.seal(sample(), "kratke".toCharArray()) }
        assertTrue(r.isFailure)
        assertTrue(SealedBackup.hasSealable(sample()))
        assertFalse(SealedBackup.hasSealable("""{"app":"reallyFAST","macros":[],"pinned_clips":[]}"""))
        assertFalse(SealedBackup.hasSealable("neni json"))
    }

    @Test
    fun stripRemovesSealedPartWithoutPassword() {
        val sealed = SealedBackup.seal(sample(), pw)
        val stripped = JSONObject(SealedBackup.strip(sealed)!!)
        assertFalse(stripped.has(SealedBackup.FIELD))
        assertFalse(stripped.has("macros"))
        assertNotNull(stripped.optJSONObject("settings"))
    }

    @Test
    fun twoSealsOfTheSameDataDiffer() {
        assertTrue(SealedBackup.seal(sample(), pw) != SealedBackup.seal(sample(), pw))
    }
}
