package com.vxpemu.android.emulator

import android.content.Context
import java.nio.ByteBuffer

/** Kotlin-facing boundary for the small Rust/JNI libretro frontend. */
object NativeBridge {
    private var loadError: String? = null

    init {
        try {
            // Load the completed libretro core in the same class-loader
            // namespace before the bridge dynamically opens it by path.
            System.loadLibrary("vxpemu")
            System.loadLibrary("vxpemu_android")
        } catch (error: UnsatisfiedLinkError) {
            loadError = error.message ?: "The Android native library could not be loaded"
        }
    }

    fun initialize(context: Context): String {
        loadError?.let { return it }
        return try {
            nativeInitialize(context.applicationInfo.nativeLibraryDir)
        } catch (error: UnsatisfiedLinkError) {
            error.message ?: "The emulator bridge could not be initialized"
        } catch (error: Exception) {
            error.message ?: "The emulator bridge could not be initialized"
        }
    }

    fun isLoaded(): Boolean = loadError == null

    external fun nativeInitialize(nativeLibraryDirectory: String): String
    external fun nativeLoadGame(
        path: String,
        saveDirectory: String,
        virtualKeypad: Boolean,
        persistence: Boolean,
        landscape: Boolean,
    ): String
    external fun nativeUnloadGame()
    external fun nativeRunFrame(): Boolean
    external fun nativeResetGame(): Boolean
    external fun nativeSetVirtualKeypad(enabled: Boolean)
    external fun nativeSetOrientation(landscape: Boolean)
    external fun nativeSetPad(id: Int, pressed: Boolean)
    external fun nativeSetKeyboard(id: Int, pressed: Boolean)
    external fun nativeSetAnalog(index: Int, axis: Int, value: Int)
    external fun nativeClearInput()
    external fun nativeSetPointer(x: Int, y: Int, pressed: Boolean)
    external fun nativeFrameWidth(): Int
    external fun nativeFrameHeight(): Int
    external fun nativeCopyFrame(buffer: ByteBuffer): Boolean
    external fun nativeSaveState(path: String): String
    external fun nativeLoadState(path: String): String
    external fun nativeCoreInfo(): String
    external fun nativeInspect(data: ByteArray, fileName: String): com.vxpemu.android.data.PackageMetadata?
}
