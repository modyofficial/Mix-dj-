#include <jni.h>
#include <vector>
#include "mixdj/analysis.h"
#include "mixdj/autodj.h"

extern "C" {

JNIEXPORT jdoubleArray JNICALL
Java_com_mixdj_studio_NativeEngine_analyze(JNIEnv* env, jobject, jshortArray pcm, jint sampleRate) {
    try {
        const jsize len = env->GetArrayLength(pcm);
        jshort* p = env->GetShortArrayElements(pcm, nullptr);
        if (!p) return nullptr;
        const mixdj::TrackProfile t = mixdj::analyzeTrack(reinterpret_cast<const int16_t*>(p), size_t(len / 2), double(sampleRate));
        env->ReleaseShortArrayElements(pcm, p, JNI_ABORT);
        const jdouble out[11] = {t.bpm, t.bpmConfidence, double(t.keyTonic), t.keyMinor ? 1.0 : 0.0, t.keyScore,
                                 t.bassRatio, t.brightRatio, t.rmsDb, t.peakDb, t.crestDb, t.durationSec};
        jdoubleArray arr = env->NewDoubleArray(11);
        if (!arr) return nullptr;
        env->SetDoubleArrayRegion(arr, 0, 11, out);
        return arr;
    } catch (...) { return nullptr; }
}

JNIEXPORT jshortArray JNICALL
Java_com_mixdj_studio_NativeEngine_render(JNIEnv* env, jobject, jshortArray pcm, jint sampleRate, jdouble rate,
                                          jfloat room, jfloat damping, jfloat wet, jfloat preDelayMs,
                                          jdouble bassDb, jdouble trebleDb) {
    try {
        const jsize len = env->GetArrayLength(pcm);
        jshort* p = env->GetShortArrayElements(pcm, nullptr);
        if (!p) return nullptr;
        mixdj::SlowedReverbParams prm;
        prm.rate = rate; prm.room = room; prm.damping = damping; prm.wet = wet;
        prm.preDelayMs = preDelayMs; prm.bassDb = bassDb; prm.trebleDb = trebleDb;
        std::vector<int16_t> out = mixdj::renderInt16(reinterpret_cast<const int16_t*>(p), size_t(len / 2), double(sampleRate), prm);
        env->ReleaseShortArrayElements(pcm, p, JNI_ABORT);
        jshortArray arr = env->NewShortArray(jsize(out.size()));
        if (!arr) return nullptr;
        env->SetShortArrayRegion(arr, 0, jsize(out.size()), reinterpret_cast<const jshort*>(out.data()));
        return arr;
    } catch (...) { return nullptr; }
}

}  // extern "C"
