package com.skar.photocatalogs

import android.content.Context
import androidx.annotation.OptIn
import android.hardware.camera2.CameraCharacteristics
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * What "macro" means on this phone. Many phones keep their macro lens private to the stock camera app,
 * so when no closer-focusing back camera is exposed we fall back to the main camera at 2x zoom
 * (hold the phone a bit further back, where it can still focus, and the item still fills the frame).
 */
data class MacroSupport(
    val closeFocusCamera: CameraSelector?,
    val backCameraCount: Int,
)

const val MACRO_FALLBACK_ZOOM = 2f

@OptIn(ExperimentalCamera2Interop::class)
suspend fun detectMacroSupport(context: Context): MacroSupport {
    val provider = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cont.resume(future.get())
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val backs = provider.availableCameraInfos.filter { it.lensFacing == CameraSelector.LENS_FACING_BACK }
    // Minimum focus distance is in diopters (1/metres): bigger number = focuses closer. 0 = fixed focus.
    fun closestFocus(info: CameraInfo): Float =
        Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

    // DEFAULT_BACK_CAMERA resolves to the first back-facing camera.
    val main = backs.firstOrNull()
    val mainFocus = main?.let(::closestFocus) ?: 0f
    val best = backs.filter { it != main }.maxByOrNull(::closestFocus)
    val closer = best?.takeIf { closestFocus(it) > mainFocus * 1.2f }

    return MacroSupport(closeFocusCamera = closer?.cameraSelector, backCameraCount = backs.size)
}
