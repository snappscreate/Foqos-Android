package com.foqos.android.service.accessibility

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore

/**
 * Resolve the device's own camera entry point rather than hardcoding OEM package names.
 * If Android shows an app chooser, there is no selected default and nothing is exempted.
 */
object CameraAppResolver {
    fun defaultCameraPackage(context: Context): String? {
        val pm = context.packageManager
        val cameraIntents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CAMERA),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        return cameraIntents.firstNotNullOfOrNull { intent ->
            val info = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val name = info?.activityInfo?.packageName
            name?.takeIf {
                it.isNotBlank() && it != "android" &&
                    it != "com.android.intentresolver" &&
                    it != "com.google.android.intentresolver" &&
                    !info.activityInfo.name.orEmpty().contains("ResolverActivity")
            }
        }
    }
}
