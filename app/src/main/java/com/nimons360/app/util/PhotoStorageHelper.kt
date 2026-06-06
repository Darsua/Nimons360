package com.nimons360.app.util

import android.content.Context
import android.graphics.Bitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhotoStorageHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val locationsDir: File
        get() = File(context.filesDir, "locations").also { it.mkdirs() }

    fun savePhoto(entityId: Int, bitmap: Bitmap): String {
        val file = File(locationsDir, "${entityId}_${java.util.UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return file.absolutePath
    }

    fun deletePhotos(paths: List<String>) {
        paths.forEach { path -> File(path).takeIf { it.exists() }?.delete() }
    }
}
