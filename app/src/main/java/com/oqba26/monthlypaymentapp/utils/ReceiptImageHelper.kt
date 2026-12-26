package com.oqba26.monthlypaymentapp.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object ReceiptImageHelper {
    private const val MAX_DIMENSION_PX = 1280
    private const val JPEG_QUALITY = 78
    private const val SCAN_CACHE_DIR = "receipt_scans"
    private const val PERMANENT_DIR = "receipts"

    fun createCameraCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, SCAN_CACHE_DIR).apply { mkdirs() }
        return File(dir, "scan_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
    }

    fun getUriForCaptureFile(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * تصویر را با حفظ جهت EXIF، کاهش اندازه تا سقف ۱۲۸۰ پیکسل و فشرده‌سازی JPEG آماده می‌کند.
     * هم برای دقت OCR روی رسید رول‌شده عالی است و هم حجم ذخیره دائمی روی سرور (~۶۰–۱۶۰KB) را کم نگه می‌دارد.
     */
    suspend fun compressUriToTempJpeg(context: Context, sourceUri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val boundsStream = context.contentResolver.openInputStream(sourceUri)
                    ?: error("باز کردن تصویر رسید ناموفق بود")
                boundsStream.use { input ->
                    // decodeStream با inJustDecodeBounds=true همیشه null برمی‌گرداند؛ این طبیعی است.
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                }

                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                    error("فرمت یا فایل تصویر رسید معتبر نیست")
                }

                val sampleSize = calculateInSampleSize(
                    width = boundsOpts.outWidth,
                    height = boundsOpts.outHeight,
                    maxDim = MAX_DIMENSION_PX
                )

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decodeStream = context.contentResolver.openInputStream(sourceUri)
                    ?: error("باز کردن تصویر رسید ناموفق بود")
                val decoded = decodeStream.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: error("خواندن تصویر رسید ناموفق بود")

                val rotation = readExifRotation(context, sourceUri)
                val rotated = if (rotation != 0f) rotateBitmap(decoded, rotation) else decoded
                val scaled = scaleDownIfNeeded(rotated, MAX_DIMENSION_PX)

                val outFile = createCameraCaptureFile(context)
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                }

                if (scaled !== rotated) scaled.recycle()
                if (rotated !== decoded) rotated.recycle()
                decoded.recycle()

                outFile
            }.onFailure { err ->
                Log.e("ReceiptImageHelper", "compressUriToTempJpeg failed for $sourceUri", err)
            }
        }

    /**
     * کپی دائمی تصویر فشرده برای یک رکورد پرداخت در حافظه داخلی اپ (جهت آپلود آفلاین و مشاهده سریع).
     */
    fun copyToPermanentReceiptFile(context: Context, sourcePath: String, paymentId: String): String? {
        return try {
            val src = File(sourcePath)
            if (!src.exists() || src.length() == 0L) return null
            val dir = File(context.filesDir, PERMANENT_DIR).apply { mkdirs() }
            val dst = File(dir, "$paymentId.jpg")
            if (src.absolutePath != dst.absolutePath) {
                src.copyTo(dst, overwrite = true)
            }
            dst.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedReceiptFile(context: Context, paymentId: String): File {
        val dir = File(context.filesDir, PERMANENT_DIR).apply { mkdirs() }
        return File(dir, "$paymentId.jpg")
    }

    fun deleteTempScanSafely(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val f = File(path)
            if (f.exists() && f.parentFile?.name == SCAN_CACHE_DIR) {
                f.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun readExifRotation(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        if (largest > maxDim * 2) {
            var half = largest / 2
            while ((half / inSampleSize) >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
