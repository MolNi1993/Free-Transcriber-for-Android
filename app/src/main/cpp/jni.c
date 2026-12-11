#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <stdbool.h>
#include <stdatomic.h>
#include "whisper.h"
#include "ggml.h"

#define UNUSED(x) (void)(x)

/* Set from any thread to stop a running whisper_full() as soon as possible.
 * Read by plain C callbacks (some run on ggml worker threads, where no JNI
 * call is allowed). */
static atomic_int g_abort = 0;

static bool abort_cb(void *user_data) {
    UNUSED(user_data);
    return atomic_load(&g_abort) != 0;
}

static bool encoder_begin_cb(struct whisper_context *c, struct whisper_state *s, void *user_data) {
    UNUSED(c); UNUSED(s); UNUSED(user_data);
    return atomic_load(&g_abort) == 0;   /* false = stop before the next 30 s window */
}

JNIEXPORT jlong JNICALL
Java_app_transcriber_WhisperLib_00024Companion_initContext(
        JNIEnv *env, jobject thiz, jstring model_path_str) {
    UNUSED(thiz);
    const char *model_path = (*env)->GetStringUTFChars(env, model_path_str, NULL);
    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    struct whisper_context *context = whisper_init_from_file_with_params(model_path, cparams);
    (*env)->ReleaseStringUTFChars(env, model_path_str, model_path);
    return (jlong) context;
}

JNIEXPORT void JNICALL
Java_app_transcriber_WhisperLib_00024Companion_freeContext(
        JNIEnv *env, jobject thiz, jlong context_ptr) {
    UNUSED(env); UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    if (context != NULL) whisper_free(context);
}

JNIEXPORT void JNICALL
Java_app_transcriber_WhisperLib_00024Companion_setAbort(
        JNIEnv *env, jobject thiz, jboolean value) {
    UNUSED(env); UNUSED(thiz);
    atomic_store(&g_abort, value == JNI_TRUE ? 1 : 0);
}

struct cb_ctx {
    JNIEnv *env;
    jobject obj;
    jmethodID mid;
};

/* Called on the thread that runs whisper_full(), i.e. the JNI caller thread. */
static void progress_cb(struct whisper_context *c, struct whisper_state *s,
                        int progress, void *user_data) {
    UNUSED(c); UNUSED(s);
    struct cb_ctx *cc = (struct cb_ctx *) user_data;
    if (cc != NULL && cc->obj != NULL && cc->mid != NULL) {
        (*cc->env)->CallVoidMethod(cc->env, cc->obj, cc->mid, (jint) progress);
        if ((*cc->env)->ExceptionCheck(cc->env)) {
            (*cc->env)->ExceptionClear(cc->env);
        }
    }
}

JNIEXPORT jint JNICALL
Java_app_transcriber_WhisperLib_00024Companion_fullTranscribe(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint num_threads,
        jstring lang_str, jstring prompt_str, jboolean translate,
        jfloatArray audio_data, jobject progress_obj) {
    UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    if (context == NULL) return -10;

    jfloat *audio = (*env)->GetFloatArrayElements(env, audio_data, NULL);
    const jsize audio_len = (*env)->GetArrayLength(env, audio_data);

    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime   = false;
    params.print_progress   = false;
    params.print_timestamps = false;
    params.print_special    = false;
    params.translate        = (translate == JNI_TRUE);
    params.n_threads        = num_threads;
    params.offset_ms        = 0;
    params.no_context       = true;
    params.single_segment   = false;
    params.token_timestamps = true;

    /* language code: copied into a local buffer (no leak, max. "auto" + NUL) */
    char lang_buf[8] = "auto";
    const char *lang = (*env)->GetStringUTFChars(env, lang_str, NULL);
    if (lang != NULL && strlen(lang) > 0 && strlen(lang) < sizeof(lang_buf)) {
        strncpy(lang_buf, lang, sizeof(lang_buf) - 1);
        lang_buf[sizeof(lang_buf) - 1] = '\0';
    }
    if (lang != NULL) (*env)->ReleaseStringUTFChars(env, lang_str, lang);
    params.language = lang_buf;
    params.detect_language = false;   /* "auto" is resolved by whisper itself */

    /* optional initial prompt (e.g. to steer the script used for Chinese) */
    const char *prompt = NULL;
    if (prompt_str != NULL) {
        prompt = (*env)->GetStringUTFChars(env, prompt_str, NULL);
        if (prompt != NULL && strlen(prompt) > 0) params.initial_prompt = prompt;
    }

    struct cb_ctx cc = { env, NULL, NULL };
    if (progress_obj != NULL) {
        jclass cls = (*env)->GetObjectClass(env, progress_obj);
        cc.mid = (*env)->GetMethodID(env, cls, "onProgress", "(I)V");
        cc.obj = progress_obj;
        params.progress_callback = progress_cb;
        params.progress_callback_user_data = &cc;
    }
    params.encoder_begin_callback = encoder_begin_cb;
    params.encoder_begin_callback_user_data = NULL;
    params.abort_callback = abort_cb;
    params.abort_callback_user_data = NULL;

    whisper_reset_timings(context);
    int result = whisper_full(context, params, audio, audio_len);

    if (prompt != NULL) (*env)->ReleaseStringUTFChars(env, prompt_str, prompt);
    (*env)->ReleaseFloatArrayElements(env, audio_data, audio, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getSegmentCount(
        JNIEnv *env, jobject thiz, jlong context_ptr) {
    UNUSED(env); UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    return whisper_full_n_segments(context);
}

JNIEXPORT jstring JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getSegmentText(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    const char *text = whisper_full_get_segment_text(context, index);
    /* Text is returned as raw bytes: whisper can split a multi-byte UTF-8
     * character across segments, which NewStringUTF would reject. */
    jsize len = (jsize) strlen(text);
    jbyteArray arr = (*env)->NewByteArray(env, len);
    (*env)->SetByteArrayRegion(env, arr, 0, len, (const jbyte *) text);
    jclass str_cls = (*env)->FindClass(env, "java/lang/String");
    jmethodID ctor = (*env)->GetMethodID(env, str_cls, "<init>", "([BLjava/lang/String;)V");
    jstring charset = (*env)->NewStringUTF(env, "UTF-8");
    jstring out = (jstring) (*env)->NewObject(env, str_cls, ctor, arr, charset);
    (*env)->DeleteLocalRef(env, arr);
    (*env)->DeleteLocalRef(env, charset);
    (*env)->DeleteLocalRef(env, str_cls);
    return out;
}

/* timestamps returned in milliseconds (whisper stores 10 ms units) */
JNIEXPORT jlong JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getSegmentT0(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    UNUSED(env); UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    return (jlong) whisper_full_get_segment_t0(context, index) * 10;
}

JNIEXPORT jlong JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getSegmentT1(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    UNUSED(env); UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    return (jlong) whisper_full_get_segment_t1(context, index) * 10;
}

JNIEXPORT jstring JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getDetectedLanguage(
        JNIEnv *env, jobject thiz, jlong context_ptr) {
    UNUSED(thiz);
    struct whisper_context *context = (struct whisper_context *) context_ptr;
    int id = whisper_full_lang_id(context);
    const char *code = (id >= 0) ? whisper_lang_str(id) : "";
    return (*env)->NewStringUTF(env, code != NULL ? code : "");
}

JNIEXPORT jstring JNICALL
Java_app_transcriber_WhisperLib_00024Companion_getSystemInfo(
        JNIEnv *env, jobject thiz) {
    UNUSED(thiz);
    const char *info = whisper_print_system_info();
    return (*env)->NewStringUTF(env, info);
}
