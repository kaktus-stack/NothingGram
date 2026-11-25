#include "AndroidContext.h"

#include "sdk/android/native_api/jni/jvm.h"

namespace tgcalls {

AndroidContext::AndroidContext(JNIEnv *env, jobject peerInstance, jobject groupInstance, bool screencast) {
    jclass localClass = env->FindClass("org/telegram/messenger/voip/VideoCapturerDevice");
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        localClass = nullptr;
    }
    if (localClass) {
        VideoCapturerDeviceClass = (jclass) env->NewGlobalRef(localClass);
        env->DeleteLocalRef(localClass);
        jmethodID initMethodId = env->GetMethodID(VideoCapturerDeviceClass, "<init>", "(Z)V");
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            initMethodId = nullptr;
        }
        if (initMethodId) {
            jobject localObj = env->NewObject(VideoCapturerDeviceClass, initMethodId, screencast);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                localObj = nullptr;
            }
            if (localObj) {
                javaCapturer = env->NewGlobalRef(localObj);
                env->DeleteLocalRef(localObj);
            }
        }
    }
    if (peerInstance) {
        javaPeerInstance = env->NewGlobalRef(peerInstance);
    }
    if (groupInstance) {
        javaGroupInstance = env->NewGlobalRef(groupInstance);
    }
}

AndroidContext::~AndroidContext() {
    JNIEnv *env = webrtc::AttachCurrentThreadIfNeeded();

    if (VideoCapturerDeviceClass && javaCapturer) {
        jmethodID onDestroyMethodId = env->GetMethodID(VideoCapturerDeviceClass, "onDestroy", "()V");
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

    if (VideoCapturerDeviceClass) {
        env->DeleteGlobalRef(VideoCapturerDeviceClass);
        VideoCapturerDeviceClass = nullptr;
    }

    if (javaPeerInstance) {
        env->DeleteGlobalRef(javaPeerInstance);
    }
    if (javaGroupInstance) {
        env->DeleteGlobalRef(javaGroupInstance);
    }
}

void AndroidContext::setJavaPeerInstance(JNIEnv *env, jobject instance) {
    javaPeerInstance = env->NewGlobalRef(instance);
}

void AndroidContext::setJavaGroupInstance(JNIEnv *env, jobject instance) {
    javaGroupInstance = env->NewGlobalRef(instance);
}

jobject AndroidContext::getJavaPeerInstance() {
    return javaPeerInstance;
}

jobject AndroidContext::getJavaGroupInstance() {
    return javaGroupInstance;
}

jobject AndroidContext::getJavaCapturer() {
    return javaCapturer;
}

jclass AndroidContext::getJavaCapturerClass() {
    return VideoCapturerDeviceClass;
}

}  // namespace tgcalls
