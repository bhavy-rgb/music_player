/* JNI surface for app.scorp.audio.NativeEngine (Kotlin object).
 *
 * Every function is a thin adapter: convert, delegate, convert back. The
 * engine itself never sees JNI types, so it stays testable from the CLI
 * harness in engine/tools.
 */
#include <jni.h>

#include "scorp_engine.h"

namespace {

constexpr jlong kInvalid = -1;

scorp_engine* as_engine(jlong handle) {
    return reinterpret_cast<scorp_engine*>(static_cast<intptr_t>(handle));
}

jstring to_jstring(JNIEnv* env, const char* utf8) {
    if (utf8 == nullptr) utf8 = "";
    return env->NewStringUTF(utf8);
}

jstring error_string(JNIEnv* env, int code) {
    const char* message = scorp_last_error();
    if (message == nullptr || message[0] == '\0') {
        switch (code) {
            case SCORP_ERR_ARGUMENT: message = "invalid argument"; break;
            case SCORP_ERR_DEVICE: message = "audio device error"; break;
            case SCORP_ERR_DECODE: message = "decoder error"; break;
            case SCORP_ERR_NOT_FOUND: message = "track not found"; break;
            default: message = "unknown engine error"; break;
        }
    }
    return env->NewStringUTF(message);
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_app_scorp_audio_NativeEngine_version(JNIEnv* env, jobject) {
    return to_jstring(env, scorp_version());
}

JNIEXPORT jstring JNICALL Java_app_scorp_audio_NativeEngine_lastError(JNIEnv* env, jobject) {
    return to_jstring(env, scorp_last_error());
}

JNIEXPORT jlong JNICALL Java_app_scorp_audio_NativeEngine_create(JNIEnv* env, jobject) {
    scorp_engine* engine = scorp_engine_create();
    if (engine == nullptr) {
        return kInvalid;
    }
    return static_cast<jlong>(reinterpret_cast<intptr_t>(engine));
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_destroy(JNIEnv*, jobject, jlong handle) {
    scorp_engine_destroy(as_engine(handle));
}

JNIEXPORT jstring JNICALL Java_app_scorp_audio_NativeEngine_deviceName(JNIEnv* env, jobject, jlong handle) {
    return to_jstring(env, scorp_engine_device_name(as_engine(handle)));
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_setMasterVolume(
    JNIEnv*, jobject, jlong handle, jfloat volume) {
    scorp_engine_set_volume(as_engine(handle), volume);
}

JNIEXPORT jlong JNICALL Java_app_scorp_audio_NativeEngine_load(
    JNIEnv* env, jobject, jlong handle, jstring path) {
    if (path == nullptr) return SCORP_ERR_ARGUMENT;

    const char* utf8 = env->GetStringUTFChars(path, nullptr);
    if (utf8 == nullptr) return SCORP_ERR_ARGUMENT;

    int64_t id = scorp_track_load(as_engine(handle), utf8);
    env->ReleaseStringUTFChars(path, utf8);
    return static_cast<jlong>(id);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_unload(JNIEnv*, jobject, jlong handle, jlong track) {
    scorp_track_unload(as_engine(handle), track);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_play(JNIEnv*, jobject, jlong handle, jlong track) {
    scorp_track_play(as_engine(handle), track);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_pause(JNIEnv*, jobject, jlong handle, jlong track) {
    scorp_track_pause(as_engine(handle), track);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_stop(JNIEnv*, jobject, jlong handle, jlong track) {
    scorp_track_stop(as_engine(handle), track);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_seek(
    JNIEnv*, jobject, jlong handle, jlong track, jlong position_ms) {
    scorp_track_seek(as_engine(handle), track, position_ms);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_setTrackVolume(
    JNIEnv*, jobject, jlong handle, jlong track, jfloat volume) {
    scorp_track_set_volume(as_engine(handle), track, volume);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_setLooping(
    JNIEnv*, jobject, jlong handle, jlong track, jboolean looping) {
    scorp_track_set_looping(as_engine(handle), track, looping == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_fadeIn(
    JNIEnv*, jobject, jlong handle, jlong track, jint milliseconds) {
    scorp_track_fade_in(as_engine(handle), track, milliseconds);
}

JNIEXPORT void JNICALL Java_app_scorp_audio_NativeEngine_fadeOut(
    JNIEnv*, jobject, jlong handle, jlong track, jint milliseconds) {
    scorp_track_fade_out(as_engine(handle), track, milliseconds);
}

JNIEXPORT jlong JNICALL Java_app_scorp_audio_NativeEngine_positionMs(
    JNIEnv*, jobject, jlong handle, jlong track) {
    return static_cast<jlong>(scorp_track_position_ms(as_engine(handle), track));
}

JNIEXPORT jlong JNICALL Java_app_scorp_audio_NativeEngine_durationMs(
    JNIEnv*, jobject, jlong handle, jlong track) {
    return static_cast<jlong>(scorp_track_duration_ms(as_engine(handle), track));
}

JNIEXPORT jboolean JNICALL Java_app_scorp_audio_NativeEngine_isPlaying(
    JNIEnv*, jobject, jlong handle, jlong track) {
    return scorp_track_is_playing(as_engine(handle), track) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_app_scorp_audio_NativeEngine_atEnd(
    JNIEnv*, jobject, jlong handle, jlong track) {
    return scorp_track_at_end(as_engine(handle), track) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_app_scorp_audio_NativeEngine_trackCount(JNIEnv*, jobject, jlong handle) {
    return scorp_track_count(as_engine(handle));
}

}  // extern "C"
