// the jni half of 3d sims; handles are only ever passed back from StageNative.kt on the playback thread
#include <jni.h>

#include "engine.h"

using stage::Engine;

namespace {
struct StageHandle {
    Engine engine;
    int channels;
    StageHandle(int sampleRate, int ch) : engine(sampleRate, ch), channels(ch) {}
};

StageHandle* handleOf(jlong handle) { return handle == 0 ? nullptr : reinterpret_cast<StageHandle*>(handle); }
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_loadHrtf(JNIEnv* env, jobject, jbyteArray data) {
    if (data == nullptr) return JNI_FALSE;
    jsize size = env->GetArrayLength(data);
    if (size <= 0) return JNI_FALSE;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) return JNI_FALSE;
    bool ok = stage::loadHrtf(reinterpret_cast<const uint8_t*>(bytes), static_cast<size_t>(size));
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_create(JNIEnv*, jobject, jint sampleRate, jint channels) {
    if (sampleRate <= 0 || channels < 2 || channels > 8) return 0;
    return reinterpret_cast<jlong>(new StageHandle(sampleRate, channels));
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_setParams(JNIEnv* env, jobject, jlong handle, jfloatArray params) {
    StageHandle* h = handleOf(handle);
    if (h == nullptr || params == nullptr) return;
    jsize count = env->GetArrayLength(params);
    if (count != stage::ParamCount) return;
    float values[stage::ParamCount];
    env->GetFloatArrayRegion(params, 0, count, values);
    h->engine.setParams(values, count);
}

JNIEXPORT jboolean JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_process(JNIEnv* env, jobject, jlong handle, jobject input, jint inputOffset,
                                                       jobject output, jint frames) {
    if (handle == 0 || input == nullptr || output == nullptr || inputOffset < 0 || frames <= 0) return JNI_TRUE;
    StageHandle* h = handleOf(handle);
    auto* in = static_cast<uint8_t*>(env->GetDirectBufferAddress(input));
    auto* out = static_cast<int16_t*>(env->GetDirectBufferAddress(output));
    const jlong inCap = env->GetDirectBufferCapacity(input);
    const jlong outCap = env->GetDirectBufferCapacity(output);
    if (h == nullptr || in == nullptr || out == nullptr || inCap < 0 || outCap < 0) return JNI_TRUE;
    const jlong inNeeded = static_cast<jlong>(frames) * static_cast<jlong>(h->channels) * 2;
    const jlong outNeeded = static_cast<jlong>(frames) * 4;
    if (static_cast<jlong>(inputOffset) + inNeeded > inCap || outNeeded > outCap) return JNI_TRUE;
    return h->engine.process(reinterpret_cast<const int16_t*>(in + inputOffset), out, frames) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_levels(JNIEnv* env, jobject, jlong handle, jfloatArray out) {
    StageHandle* h = handleOf(handle);
    if (h == nullptr || out == nullptr || env->GetArrayLength(out) < stage::KindCount) return;
    float values[stage::KindCount];
    h->engine.levels(values);
    env->SetFloatArrayRegion(out, 0, stage::KindCount, values);
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_clear(JNIEnv*, jobject, jlong handle) {
    if (StageHandle* h = handleOf(handle)) h->engine.clear();
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_myplayerfx_stage_StageNative_destroy(JNIEnv*, jobject, jlong handle) {
    delete handleOf(handle);
}

}
