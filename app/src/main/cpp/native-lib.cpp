#include <jni.h>

#include <vector>

#include "AudioEngine.h"

static vs::AudioEngine gEngine;

template <typename T, typename A, typename Get, typename Rel>
static std::vector<T> toVec(JNIEnv* env, A arr, Get get, Rel rel) {
    jsize n = env->GetArrayLength(arr);
    auto* p = (env->*get)(arr, nullptr);
    std::vector<T> v(p, p + n);
    (env->*rel)(arr, p, JNI_ABORT);
    return v;
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeStart(JNIEnv*, jobject) {
    return gEngine.start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeStop(JNIEnv*, jobject) {
    gEngine.stop();
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeSetBow(JNIEnv*, jobject, jfloat level) {
    gEngine.setBow(level);
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeSetPitch(JNIEnv*, jobject, jfloat hz) {
    gEngine.setPitch(hz);
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeSqueak(JNIEnv*, jobject) {
    gEngine.squeak();
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeFx(JNIEnv*, jobject, jint type) {
    gEngine.fx(type);
}

JNIEXPORT jlong JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeStartSong(
        JNIEnv* env, jobject, jfloatArray times, jintArray kinds, jfloatArray freqs,
        jfloatArray durs, jfloatArray gains, jfloat delaySec) {
    auto t = toVec<float>(env, times, &JNIEnv::GetFloatArrayElements, &JNIEnv::ReleaseFloatArrayElements);
    auto k = toVec<int>(env, kinds, &JNIEnv::GetIntArrayElements, &JNIEnv::ReleaseIntArrayElements);
    auto f = toVec<float>(env, freqs, &JNIEnv::GetFloatArrayElements, &JNIEnv::ReleaseFloatArrayElements);
    auto d = toVec<float>(env, durs, &JNIEnv::GetFloatArrayElements, &JNIEnv::ReleaseFloatArrayElements);
    auto g = toVec<float>(env, gains, &JNIEnv::GetFloatArrayElements, &JNIEnv::ReleaseFloatArrayElements);
    if (k.size() != t.size() || f.size() != t.size() || d.size() != t.size() || g.size() != t.size()) return -1;
    return static_cast<jlong>(gEngine.startSong(t, k, f, d, g, delaySec));
}

JNIEXPORT void JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeStopSong(JNIEnv*, jobject) {
    gEngine.stopSong();
}

JNIEXPORT jboolean JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeGetTimestamp(JNIEnv* env, jobject, jlongArray out) {
    int64_t frame = 0, nanos = 0;
    if (!gEngine.getTimestamp(&frame, &nanos)) return JNI_FALSE;
    jlong vals[2] = {static_cast<jlong>(frame), static_cast<jlong>(nanos)};
    env->SetLongArrayRegion(out, 0, 2, vals);
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeFramesRendered(JNIEnv*, jobject) {
    return static_cast<jlong>(gEngine.framesRendered());
}

JNIEXPORT jint JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeSampleRate(JNIEnv*, jobject) {
    return gEngine.sampleRate();
}

JNIEXPORT jdouble JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeLatencyMillis(JNIEnv*, jobject) {
    return gEngine.latencyMillis();
}

JNIEXPORT jstring JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeInfo(JNIEnv* env, jobject) {
    return env->NewStringUTF(gEngine.info().c_str());
}

JNIEXPORT jint JNICALL
Java_com_hoangbinhan_violinsim_audio_NativeAudio_nativeRestartCount(JNIEnv*, jobject) {
    return gEngine.restartCount();
}

}  // extern "C"
