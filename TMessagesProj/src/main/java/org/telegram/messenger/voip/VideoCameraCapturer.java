package org.telegram.messenger.voip;

import org.webrtc.CapturerObserver;

public class VideoCameraCapturer {

    private VideoCapturerDevice capturerDevice;

    public VideoCameraCapturer() {
    }

    public void init(long ptr, boolean frontCamera) {
        if (capturerDevice != null) {
            capturerDevice.onDestroy();
            capturerDevice = null;
        }
        capturerDevice = new VideoCapturerDevice(false);
        capturerDevice.init(ptr, frontCamera ? "front" : "back");
    }

    public void onStateChanged(long ptr, int state) {
        if (capturerDevice != null) {
            capturerDevice.onStateChanged(ptr, state);
        }
    }

    public void onAspectRatioRequested(float aspectRatio) {
        if (capturerDevice != null) {
            capturerDevice.onAspectRatioRequested(aspectRatio);
        }
    }

    public void onDestroy() {
        if (capturerDevice != null) {
            capturerDevice.onDestroy();
            capturerDevice = null;
        }
    }

    public static native CapturerObserver nativeGetJavaVideoCapturerObserver(long ptr);
}
