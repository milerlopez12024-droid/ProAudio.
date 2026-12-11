package com.proaudiorack.dsp;

import android.os.ParcelFileDescriptor;

interface IRackAudioService {
    void destroy();
    int getUid();
    boolean startSystemAudioCapture(int sampleRate, int channelCount, boolean lowLatencyMode, in ParcelFileDescriptor writePipe);
    void setLowLatencyMode(boolean enabled);
    void stopSystemAudioCapture();
    boolean isCapturing();
}
