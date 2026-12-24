#include <jni.h>
#include "rnnoise.h"

#define FRAME 480

JNIEXPORT jlong JNICALL Java_dev_videodiary_capture_RnNoise_create(JNIEnv *env, jobject self) {
    if (rnnoise_get_frame_size() != FRAME) return 0;
    return (jlong) (intptr_t) rnnoise_create(NULL);
}

/* Cleans one frame of 480 samples in place; the values have the range of 16-bit PCM. */
JNIEXPORT void JNICALL Java_dev_videodiary_capture_RnNoise_process(JNIEnv *env, jobject self, jlong state,
                                                                  jfloatArray frame) {
    float samples[FRAME];
    (*env)->GetFloatArrayRegion(env, frame, 0, FRAME, samples);
    rnnoise_process_frame((DenoiseState *) (intptr_t) state, samples, samples);
    (*env)->SetFloatArrayRegion(env, frame, 0, FRAME, samples);
}

JNIEXPORT void JNICALL Java_dev_videodiary_capture_RnNoise_destroy(JNIEnv *env, jobject self, jlong state) {
    rnnoise_destroy((DenoiseState *) (intptr_t) state);
}
