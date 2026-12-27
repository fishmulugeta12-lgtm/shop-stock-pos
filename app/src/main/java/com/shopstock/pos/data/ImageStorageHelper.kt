package com.shopstock.pos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ImageStorageHelper {

    private fun imageDir(context: Context): File {
        val dir = File(context.filesDir, "item_images")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int = 640): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, itemIdHint: String): String {
        val safeId = itemIdHint.ifBlank { "item" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(imageDir(context), "${safeId}_${System.currentTimeMillis()}.jpg")
        val scaled = scaleDown(bitmap)
        FileOutputStream(file).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
        }
        return file.absolutePath
    }

    fun saveUri(context: Context, uri: Uri, itemIdHint: String): String? {
        return try {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            saveBitmap(context, bitmap, itemIdHint)
        } catch (e: Exception) {
            null
        }
    }

    fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            null
        }
    }

    fun deleteFile(path: String) {
        if (path.isBlank()) return
        try {
            val file = File(path)
            if (file.exists()) file.delete()
        } catch (_: Exception) { }
    }
}
