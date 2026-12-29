// Tenke JNI nad whisper.cpp: nacteni modelu, prepis a preruseni. Vola se jen z jednoho pracovniho vlakna,
// preruseni (nativeAbort) smi prijit odkudkoli.
#include <jni.h>
#include <atomic>
#include <string>
#include "whisper.h"

static std::atomic<bool> stopRequested{false};

static bool shouldStop(void *) { return stopRequested.load(); }

#define WHISPER_FN(ret, name) extern "C" __attribute__((visibility("default"))) JNIEXPORT ret JNICALL Java_cz_reallyfast_WhisperNative_##name

WHISPER_FN(jlong, nativeLoad)(JNIEnv *env, jobject, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (p == nullptr) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(p, params);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(ctx);
}

WHISPER_FN(void, nativeFree)(JNIEnv *, jobject, jlong handle) {
    if (handle != 0) whisper_free(reinterpret_cast<whisper_context *>(handle));
}

WHISPER_FN(void, nativeAbort)(JNIEnv *, jobject, jboolean stop) {
    stopRequested.store(stop == JNI_TRUE);
}

// Vraci text v UTF-8 jako pole bajtu, nebo null pri chybe ci preruseni.
WHISPER_FN(jbyteArray, nativeTranscribe)(JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring language, jboolean translate, jint threads) {
    if (handle == 0) return nullptr;
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    const char *lang = env->GetStringUTFChars(language, nullptr);
    if (lang == nullptr) return nullptr;
    const std::string code(lang);
    env->ReleaseStringUTFChars(language, lang);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = code.c_str();
    params.translate = translate == JNI_TRUE; // mluveny jazyk -> anglictina
    params.no_context = true;
    params.no_timestamps = true;
    params.suppress_blank = true;
    params.suppress_nst = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    params.print_timestamps = false;
    params.abort_callback = shouldStop;
    params.abort_callback_user_data = nullptr;

    const jsize count = env->GetArrayLength(samples);
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    if (data == nullptr) return nullptr;
    const int result = whisper_full(ctx, params, data, count);
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
    if (result != 0 || stopRequested.load()) return nullptr;

    std::string text;
    const int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; i++) text += whisper_full_get_segment_text(ctx, i);
    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    if (out != nullptr) env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}
