#include "AndroidContext.h"

#include "sdk/android/native_api/jni/jvm.h"

namespace tgcalls {

AndroidContext::AndroidContext(JNIEnv *env, jobject peerInstance, jobject groupInstance, bool screencast) : isScreencast(screencast) {
    if (peerInstance) {
        javaPeerInstance = env->NewGlobalRef(peerInstance);
    }
    if (groupInstance) {
        javaGroupInstance = env->NewGlobalRef(groupInstance);
    }
    jclass localClass = env->FindClass("org/telegram/messenger/voip/VideoCameraCapturer");
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        localClass = nullptr;
    }
    if (localClass) {
        VideoCameraCapturerClass = (jclass) env->NewGlobalRef(localClass);
        jmethodID initMethodId = env->GetMethodID(VideoCameraCapturerClass, "<init>", "()V");
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            initMethodId = nullptr;
        }
        if (initMethodId) {
            jobject localObj = env->NewObject(VideoCameraCapturerClass, initMethodId);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                localObj = nullptr;
            }
            if (localObj) {
                javaCapturer = env->NewGlobalRef(localObj);
                env->DeleteLocalRef(localObj);
            }
        }
        env->DeleteLocalRef(localClass);
    }
}

AndroidContext::AndroidContext(JNIEnv *env) : AndroidContext(env, nullptr, nullptr, false) {
}

AndroidContext::~AndroidContext() {
    JNIEnv *env = webrtc::AttachCurrentThreadIfNeeded();

    if (VideoCameraCapturerClass && javaCapturer) {
        jmethodID onDestroyMethodId = env->GetMethodID(VideoCameraCapturerClass, "onDestroy", "()V");
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            onDestroyMethodId = nullptr;
        }
        if (onDestroyMethodId) {
            env->CallVoidMethod(javaCapturer, onDestroyMethodId);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
        }
        env->DeleteGlobalRef(javaCapturer);
        javaCapturer = nullptr;
    }
    if (VideoCameraCapturerClass) {
        env->DeleteGlobalRef(VideoCameraCapturerClass);
        VideoCameraCapturerClass = nullptr;
    }
    if (javaPeerInstance) {
        env->DeleteGlobalRef(javaPeerInstance);
        javaPeerInstance = nullptr;
    }
    if (javaGroupInstance) {
        env->DeleteGlobalRef(javaGroupInstance);
        javaGroupInstance = nullptr;
    }
}

jobject AndroidContext::getJavaCapturer() {
    return javaCapturer;
}

jclass AndroidContext::getJavaCapturerClass() {
    return VideoCameraCapturerClass;
}

jobject AndroidContext::getJavaInstance() {
    return javaPeerInstance != nullptr ? javaPeerInstance : javaGroupInstance;
}

jobject AndroidContext::getJavaPeerInstance() {
    return javaPeerInstance;
}

jobject AndroidContext::getJavaGroupInstance() {
    return javaGroupInstance;
}

void AndroidContext::setJavaPeerInstance(JNIEnv *env, jobject instanceObj) {
    if (javaPeerInstance) {
        env->DeleteGlobalRef(javaPeerInstance);
    }
    javaPeerInstance = instanceObj ? env->NewGlobalRef(instanceObj) : nullptr;
}

void AndroidContext::setJavaGroupInstance(JNIEnv *env, jobject instanceObj) {
    if (javaGroupInstance) {
        env->DeleteGlobalRef(javaGroupInstance);
    }
    javaGroupInstance = instanceObj ? env->NewGlobalRef(instanceObj) : nullptr;
}

}  // namespace tgcalls
