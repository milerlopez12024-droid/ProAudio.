# Keep AIDL and Shizuku UserService entrypoints intact
-keep class com.proaudiorack.dsp.IRackAudioService** { *; }
-keep class com.proaudiorack.dsp.capture.AudioCaptureUserService { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
