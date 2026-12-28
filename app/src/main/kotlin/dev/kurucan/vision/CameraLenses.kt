package dev.kurucan.vision

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider

/** Discover lenses by sensor coverage, never by manufacturer-specific camera IDs. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
class CameraLenses(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)

    fun projection(id: String): CameraProjection? = runCatching {
        val info = manager.getCameraCharacteristics(id)
        val sensor = info.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val focal = info.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return null
        if (sensor.width <= 0f || sensor.height <= 0f || focal <= 0f) return null
        CameraProjection(sensor.width, sensor.height, focal)
    }.getOrNull()

    data class Choice(val selector: CameraSelector, val projection: CameraProjection, val wider: Boolean, val id: String)

    fun choose(provider: ProcessCameraProvider, preferWide: Boolean): Choice {
        val back = CameraSelector.DEFAULT_BACK_CAMERA.filter(provider.availableCameraInfos)
        val default = back.first()
        val defaultId = Camera2CameraInfo.from(default).cameraId
        val base = projection(defaultId)
        val normal = Choice(CameraSelector.DEFAULT_BACK_CAMERA, base ?: CameraProjection.FALLBACK, false, defaultId)
        if (!preferWide || base == null) return normal
        val choices = mutableListOf(normal)
        for (camera in back) {
            val parent = Camera2CameraInfo.from(camera).cameraId
            val ids = runCatching { manager.getCameraCharacteristics(parent).physicalCameraIds }.getOrDefault(emptySet())
            for (id in listOf(parent) + ids) {
                val lens = projection(id) ?: continue
                if (lens.coverage <= base.coverage * 1.05f) continue
                val builder = CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK)
                    .addCameraFilter { infos -> infos.filter { Camera2CameraInfo.from(it).cameraId == parent } }
                if (id != parent) builder.setPhysicalCameraId(id)
                choices += Choice(builder.build(), lens, true, id)
            }
        }
        return choices.maxBy { it.projection.coverage }.also {
            Log.i("Vision", "CameraX lens=${it.id} wider=${it.wider} coverage=${it.projection.coverage}")
        }
    }
}
