#include <jni.h>

#include <atomic>
#include <string>
#include <thread>

#include "Engine.hpp"
#include "Log.hpp"

// Loaded into the game process by ModMenu's static initializer. The engine thread waits for
// libil2cpp.so and the IL2CPP domain on its own. The library is never unloaded on Android.
namespace {

Engine* g_engine = nullptr;
std::atomic<bool> g_stop{false};

// JNI wants modified UTF-8; replace every non-ASCII byte so a player name can never break NewStringUTF.
jstring toJava(JNIEnv* env, std::string s) {
    for (char& c : s)
        if (static_cast<unsigned char>(c) >= 0x80) c = '?';
    return env->NewStringUTF(s.c_str());
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) {
    if (!g_engine) {
        g_engine = new Engine(); // intentionally leaked: lives as long as the process
        std::thread([] { g_engine->run(g_stop); }).detach();
    }
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL Java_com_wrench_amongustool_ModMenu_nativeSetSpeed(JNIEnv*, jclass, jboolean on) {
    if (g_engine) g_engine->features().setSpeed(on == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_com_wrench_amongustool_ModMenu_nativeSetNoKillCooldown(JNIEnv*, jclass, jboolean on) {
    if (g_engine) g_engine->features().setNoKillCooldown(on == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_com_wrench_amongustool_ModMenu_nativeRequestReveal(JNIEnv*, jclass) {
    if (g_engine) g_engine->features().requestReveal();
}

JNIEXPORT jstring JNICALL Java_com_wrench_amongustool_ModMenu_nativeGetStatus(JNIEnv* env, jclass) {
    return toJava(env, logx::snapshot());
}

JNIEXPORT jstring JNICALL Java_com_wrench_amongustool_ModMenu_nativeGetReveal(JNIEnv* env, jclass) {
    return toJava(env, g_engine ? g_engine->features().revealText() : std::string());
}

} // extern "C"
