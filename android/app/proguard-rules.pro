# The JNI names are explicit in the Rust bridge; keep the model constructor.
-keep class com.vxpemu.android.data.PackageMetadata { *; }
-keepclassmembers class com.vxpemu.android.emulator.NativeBridge { *; }
