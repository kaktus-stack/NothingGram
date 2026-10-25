#ifndef TGCALLS_ANDROID_CONTEXT_H
#define TGCALLS_ANDROID_CONTEXT_H

#include "PlatformContext.h"
#include <jni.h>
#include <vector>
#include <memory>

namespace tgcalls {

class BroadcastPartTask;
class RequestMediaChannelDescriptionTask;

class AndroidContext final : public PlatformContext {
public:
    AndroidContext(JNIEnv *env);
    AndroidContext(JNIEnv *env, jobject peerInstance, jobject groupInstance, bool screencast);
    ~AndroidContext() override;

    jobject getJavaCapturer();
    jclass getJavaCapturerClass();

    jobject getJavaInstance();
    jobject getJavaPeerInstance();
    jobject getJavaGroupInstance();
    void setJavaPeerInstance(JNIEnv *env, jobject instanceObj);
    void setJavaGroupInstance(JNIEnv *env, jobject instanceObj);

    std::vector<std::shared_ptr<BroadcastPartTask>> audioStreamTasks;
    std::vector<std::shared_ptr<BroadcastPartTask>> videoStreamTasks;
    std::vector<std::shared_ptr<RequestMediaChannelDescriptionTask>> descriptionTasks;

private:
    jclass VideoCameraCapturerClass = nullptr;
    jobject javaCapturer = nullptr;
    jobject javaPeerInstance = nullptr;
    jobject javaGroupInstance = nullptr;
    bool isScreencast = false;

};

} // namespace tgcalls

#endif
