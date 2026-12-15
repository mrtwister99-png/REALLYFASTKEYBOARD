package cz.reallyfast

import java.io.File

/** JNI most k whisper.cpp (app/src/main/cpp). Knihovna se nacte az pri prvnim pouziti offline diktovani. */
object WhisperNative {
    /** false = knihovna na tomhle telefonu nejde nacist. */
    val available: Boolean by lazy {
        try {
            System.loadLibrary(if (hasDotProduct()) "faztwhisper_dotprod" else "faztwhisper")
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Novejsi 64bit procesory umi skalarni soucin, prepis je s nim vyrazne rychlejsi. */
    private fun hasDotProduct(): Boolean = try {
        android.os.Process.is64Bit() &&
            File("/proc/cpuinfo").readLines().filter { it.startsWith("Features") }
                .let { lines -> lines.isNotEmpty() && lines.all { " asimddp" in it && " asimdhp" in it } }
    } catch (_: Throwable) {
        false
    }

    external fun nativeLoad(path: String): Long
    external fun nativeFree(handle: Long)
    external fun nativeAbort(stop: Boolean)
    external fun nativeTranscribe(handle: Long, samples: FloatArray, language: String, translate: Boolean, threads: Int): ByteArray?
}
