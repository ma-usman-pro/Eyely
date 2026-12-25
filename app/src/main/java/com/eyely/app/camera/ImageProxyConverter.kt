package com.eyely.app.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

/**
 * Converts a CameraX YUV_420_888 ImageProxy to an upright RGB Bitmap.
 * Handles row stride and pixel stride for all three planes, then applies
 * the frame rotation. The caller owns closing the ImageProxy in a finally
 * block, so closure happens on every path including conversion failure.
 */
object ImageProxyConverter {
    fun toBitmap(image: ImageProxy): Bitmap? {
        if (image.format != ImageFormat.YUV_420_888) return null
        val nv21 = yuv420888ToNv21(image) ?: return null
        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        if (!yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 95, out)) return null
        val bytes = out.toByteArray()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val rotation = image.imageInfo.rotationDegrees
        if (rotation == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun yuv420888ToNv21(image: ImageProxy): ByteArray? {
        val planes = image.planes
        if (planes.size < 3) return null
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        // Y plane
        copyPlane(planes[0], width, height, nv21, 0, 1)

        // Interleave V then U for NV21. Chroma planes are half resolution.
        val chromaWidth = width / 2
        val chromaHeight = height / 2
        copyPlane(planes[2], chromaWidth, chromaHeight, nv21, ySize, 2)
        copyPlane(planes[1], chromaWidth, chromaHeight, nv21, ySize + 1, 2)
        return nv21
    }

    private fun copyPlane(
        plane: ImageProxy.PlaneProxy,
        width: Int,
        height: Int,
        dest: ByteArray,
        destOffset: Int,
        destPixelStride: Int
    ) {
        val buffer = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val row = ByteArray(rowStride)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            if (rowStart >= buffer.capacity()) break
            buffer.position(rowStart)
            val toRead = minOf(rowStride, buffer.remaining())
            buffer.get(row, 0, toRead)
            var destIndex = destOffset + y * width * destPixelStride
            if (pixelStride == 1 && destPixelStride == 1) {
                System.arraycopy(row, 0, dest, destIndex, minOf(width, toRead))
            } else {
                for (x in 0 until width) {
                    val srcIndex = x * pixelStride
                    if (srcIndex >= toRead || destIndex >= dest.size) break
                    dest[destIndex] = row[srcIndex]
                    destIndex += destPixelStride
                }
            }
        }
    }
}
