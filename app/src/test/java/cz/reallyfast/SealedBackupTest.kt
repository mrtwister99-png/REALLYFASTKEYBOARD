package cz.reallyfast

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Sifrovani zalohy: kulata cesta heslem i slovy, spatny klic, uprava souboru, starsi format, 12 slov a sila hesla. */
class SealedBackupTest {
    private val pw = "Modry-kocur-skace-7".toCharArray()
    private val words = ByteArray(16) { (it * 17 + 3).toByte() }

    /** Nahrada Argon2id (skutecny zkousi RustBridgeTest): zalezi na hesle, soli i parametrech. */
    private val kdf = SealedBackup.Kdf { password, salt, m, t ->
        MessageDigest.getInstance("SHA-256").run {
            update(password)
            update(salt)
            digest("$m,$t".toByteArray())
        }
    }

    private fun sample(): String = JSONObject()
        .put("app", "reallyFAST")
        .put("version", 2)
        .put("created", 1_700_000_000_000L)
        .put("settings", JSONObject().put("theme", "dark").put("key_label_x", 0.5))
        .put("macros", JSONArray().put(JSONObject().put("id", 1).put("name", "Adresa").put("text", "Ulice 1, Praha")))
        .put("pinned_clips", JSONArray().put("tajny text"))
        .put("corrections", JSONArray().put(JSONObject().put("bad", "preklep").put("good", "oprava")))
        .put("user", JSONObject().put("words", JSONArray().put(JSONObject().put("word", "mojeslovo"))))
        .put("swipe_log", JSONArray().put(JSONObject().put("word", "tazene")))
        .put("calibration", JSONArray().put(JSONObject().put("key", 1).put("sx", 0.25)))
        .put("voice", JSONArray().put(JSONObject().put("phrase", "tajnypovel").put("action", "enter")))
        .toString()

    private fun ok(result: SealedBackup.Opened) = JSONObject((result as SealedBackup.Opened.Ok).json)

    @Test
    fun passwordAndWordsBothOpenTheFile() {
        val sealed = SealedBackup.seal(sample(), pw, words, kdf)
        for (back in listOf(ok(SealedBackup.openWithPassword(sealed, pw, kdf)), ok(SealedBackup.openWithWords(sealed, words)))) {
            assertFalse(back.has(SealedBackup.FIELD))
            assertEquals("Ulice 1, Praha", back.getJSONArray("macros").getJSONObject(0).getString("text"))
            assertEquals("tajny text", back.getJSONArray("pinned_clips").getString(0))
            assertEquals("tajnypovel", back.getJSONArray("voice").getJSONObject(0).getString("phrase"))
            assertEquals("dark", back.getJSONObject("settings").getString("theme"))
        }
    }

    @Test
    fun onlySettingsStayReadable() {
        val sealed = SealedBackup.seal(sample(), pw, words, kdf)
        for (secret in listOf("Ulice 1", "tajny text", "preklep", "mojeslovo", "tazene", "tajnypovel", "calibration")) {
            assertFalse(secret, sealed.contains(secret))
        }
        assertTrue(sealed.contains("\"theme\":\"dark\""))
        assertEquals(SealedBackup.VERSION, SealedBackup.version(sealed))
        assertFalse(SealedBackup.hasSealed(sample()))
    }

    @Test
    fun wrongKeyAndTamperingAreToldApart() {
        val sealed = SealedBackup.seal(sample(), pw, words, kdf)
        assertTrue(SealedBackup.openWithPassword(sealed, "uplne-jine-heslo".toCharArray(), kdf) === SealedBackup.Opened.WrongKey)
        assertTrue(SealedBackup.openWithWords(sealed, ByteArray(16)) === SealedBackup.Opened.WrongKey)
        // uprava ctive casti: klic sedi, ale soubor uz neni ten, ktery se ukladal
        val edited = JSONObject(sealed)
        edited.getJSONObject("settings").put("theme", "light")
        assertTrue(SealedBackup.openWithPassword(edited.toString(), pw, kdf) === SealedBackup.Opened.Damaged)
        assertTrue(SealedBackup.openWithWords(edited.toString(), words) === SealedBackup.Opened.Damaged)
        // doplnena necitliva polozka mimo sifru (podstrcene makro) neprojde
        val added = JSONObject(sealed).put("macros", JSONArray())
        assertTrue(SealedBackup.openWithWords(added.toString(), words) === SealedBackup.Opened.Damaged)
        assertTrue(SealedBackup.openWithPassword("neni json", pw, kdf) === SealedBackup.Opened.Damaged)
    }

    @Test
    fun reorderedFileStillOpens() {
        val sealed = SealedBackup.seal(sample(), pw, words, kdf)
        val again = JSONObject(sealed).toString(2)
        assertEquals("dark", ok(SealedBackup.openWithWords(again, words)).getJSONObject("settings").getString("theme"))
    }

    @Test
    fun oldPasswordOnlyBackupsStillOpen() {
        val salt = ByteArray(16) { it.toByte() }
        val iv = ByteArray(12) { it.toByte() }
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec("starsi-heslo".toCharArray(), salt, 10_000, 256)).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD("fazt-backup-sealed-v1".toByteArray())
        val data = cipher.doFinal("""{"macros":[{"name":"stare"}]}""".toByteArray())
        val enc = Base64.getEncoder()
        val old = JSONObject().put("app", "reallyFAST").put(
            SealedBackup.FIELD,
            JSONObject().put("v", 2).put("kdf", "pbkdf2-sha256").put("iter", 10_000)
                .put("salt", enc.encodeToString(salt)).put("iv", enc.encodeToString(iv)).put("data", enc.encodeToString(data)),
        ).toString()
        assertEquals("stare", ok(SealedBackup.openWithPassword(old, "starsi-heslo".toCharArray(), kdf)).getJSONArray("macros").getJSONObject(0).getString("name"))
        assertTrue(SealedBackup.openWithPassword(old, "spatne-heslo".toCharArray(), kdf) === SealedBackup.Opened.WrongKey)
    }

    @Test
    fun selectionDecidesWhatIsInTheFile() {
        val onlyLook = SealedBackup.select(sample(), setOf("settings"))
        assertFalse(SealedBackup.hasSealable(onlyLook))
        assertFalse(JSONObject(onlyLook).has("macros"))
        val onlyMacros = JSONObject(SealedBackup.select(sample(), setOf("macros")))
        assertTrue(onlyMacros.has("macros"))
        assertFalse(onlyMacros.has("settings"))
        assertFalse(onlyMacros.has("voice"))
        assertTrue(SealedBackup.hasSealable(onlyMacros.toString()))
        assertFalse(SealedBackup.hasSealable("""{"user":{"version":1,"words":[],"bigrams":[]},"swipe_log":[]}"""))
    }

    @Test
    fun stripRemovesSealedPartWithoutPassword() {
        val stripped = JSONObject(SealedBackup.strip(SealedBackup.seal(sample(), pw, words, kdf))!!)
        assertFalse(stripped.has(SealedBackup.FIELD))
        assertFalse(stripped.has("macros"))
        assertNotNull(stripped.optJSONObject("settings"))
    }

    @Test
    fun recoveryWordsRoundTripAndCatchMistakes() {
        val list = RecoveryWords.parseList(listOf(File("src/main/assets/recovery-words.txt"), File("app/src/main/assets/recovery-words.txt")).first { it.isFile }.readText())
        assertEquals(list.size, list.toSet().size)
        assertEquals(list.size, list.map { it.take(4) }.toSet().size)
        assertTrue(list.all { w -> w.all { it in 'a'..'z' } })
        val written = RecoveryWords.encode(words, list)
        assertEquals(12, written.size)
        assertTrue(words.contentEquals(RecoveryWords.decode(written, list)!!))
        // velka pismena, diakritika a cisla poradi nevadi
        val messy = written.mapIndexed { i, w -> "${i + 1}. ${w.replaceFirstChar { it.uppercase() }}" }.joinToString("\n")
        assertTrue(words.contentEquals(RecoveryWords.decode(RecoveryWords.split(messy), list)!!))
        assertNull(RecoveryWords.decode(written.dropLast(1), list))
        assertNull(RecoveryWords.decode(written.dropLast(1) + "neexistuje", list))
        // spatny kontrolni soucet: posledni slovo nahrazene jinym se stejnym zacatkem bitu
        val last = list.indexOf(written.last())
        assertNull(RecoveryWords.decode(written.dropLast(1) + list[last xor 1], list))
    }

    @Test
    fun passwordStrengthRefusesWeakOnes() {
        for (bad in listOf("kratke", "1234567890", "heslo12345", "qwertzuiop", "aaaaaaaaaaaa", "klavesnice1", "Password123")) {
            assertFalse(bad, PasswordStrength.accepted(PasswordStrength.rate(bad)))
        }
        for (good in listOf("Modry-kocur-skace-7", "tri zelene hrusky na stole", "xK9#mq2!Lp")) {
            assertTrue(good, PasswordStrength.accepted(PasswordStrength.rate(good)))
        }
    }

    @Test
    fun linksAreFound() {
        val text = "posli na https://x.cz/a nebo banka-prihlaseni.com a jan@example.com. Konec vety.Dalsi"
        assertEquals(listOf("https://x.cz/a", "banka-prihlaseni.com", "jan@example.com"), findLinks(text).map { text.substring(it).trimEnd('.') })
        assertTrue(findLinks("obycejna veta, nic zvlastniho").isEmpty())
    }
}
