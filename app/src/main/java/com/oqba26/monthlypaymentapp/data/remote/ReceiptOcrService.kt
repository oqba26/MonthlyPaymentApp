package com.oqba26.monthlypaymentapp.data.remote

import android.util.Log
import com.oqba26.monthlypaymentapp.BuildConfig
import com.oqba26.monthlypaymentapp.data.model.ExpenseOcrResponse
import com.oqba26.monthlypaymentapp.data.model.ReceiptOcrResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

object ReceiptOcrService {
    private const val TAG = "ReceiptOcrService"

    private val ocrUrl: String
        get() = BuildConfig.POCKETBASE_URL.trimEnd('/') + "/api/receipt/ocr"

    private val expenseOcrUrl: String
        get() = BuildConfig.POCKETBASE_URL.trimEnd('/') + "/api/expense/ocr"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun scanReceipt(
        imageFile: File,
        authToken: String?,
    ): Result<ReceiptOcrResponse> = withContext(Dispatchers.IO) {
        try {
            if (!imageFile.exists() || imageFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("تصویر رسید نامعتبر است"))
            }
            if (authToken.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("نشست کاربری فعال نیست؛ دوباره وارد شوید"))
            }

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    imageFile.name,
                    imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                )
                .build()

            val request = Request.Builder()
                .url(ocrUrl)
                .header("Authorization", "Bearer $authToken")
                .post(body)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMsg = runCatching {
                        json.parseToJsonElement(raw).jsonObject["detail"]?.jsonPrimitive?.content
                    }.getOrNull()
                    Log.w(TAG, "Receipt OCR failed: HTTP ${response.code} body=$raw")
                    return@withContext Result.failure(
                        PocketBaseHttpException(
                            response.code,
                            serverMsg ?: "خطا در خواندن رسید (${response.code})"
                        )
                    )
                }

                val parsed = json.decodeFromString<ReceiptOcrResponse>(raw)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Receipt OCR request error", e)
            Result.failure(e)
        }
    }

    /**
     * دانلود دائمی تصویر رسید ذخیره‌شده در PocketBase جهت نمایش روی گوشی.
     */
    suspend fun downloadReceiptImage(
        paymentId: String,
        serverFileName: String,
        targetFile: File,
        authToken: String?,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val base = BuildConfig.POCKETBASE_URL.trimEnd('/')
            val url = "$base/api/files/payments/$paymentId/$serverFileName"
            val reqBuilder = Request.Builder().url(url).get()
            if (!authToken.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $authToken")
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        PocketBaseHttpException(resp.code, "خطا در دریافت تصویر رسید (${resp.code})")
                    )
                }
                val bytes = resp.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("پاسخ تصویر خالی است"))
                targetFile.parentFile?.mkdirs()
                targetFile.writeBytes(bytes)
                Result.success(targetFile)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed downloading receipt image", e)
            Result.failure(e)
        }
    }

    suspend fun scanExpenseReceipt(
        imageFile: File,
        authToken: String?,
    ): Result<ExpenseOcrResponse> = withContext(Dispatchers.IO) {
        try {
            if (!imageFile.exists() || imageFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("تصویر رسید نامعتبر است"))
            }
            if (authToken.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("نشست کاربری فعال نیست؛ دوباره وارد شوید"))
            }

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    imageFile.name,
                    imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                )
                .build()

            val request = Request.Builder()
                .url(expenseOcrUrl)
                .header("Authorization", "Bearer $authToken")
                .post(body)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMsg = runCatching {
                        json.parseToJsonElement(raw).jsonObject["detail"]?.jsonPrimitive?.content
                    }.getOrNull()
                    Log.w(TAG, "Expense OCR failed: HTTP ${response.code} body=$raw")
                    return@withContext Result.failure(
                        PocketBaseHttpException(
                            response.code,
                            serverMsg ?: "خطا در خواندن رسید خرج‌کرد (${response.code})"
                        )
                    )
                }

                val parsed = json.decodeFromString<ExpenseOcrResponse>(raw)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Expense OCR request error", e)
            Result.failure(e)
        }
    }

    suspend fun downloadExpenseReceiptImage(
        expenseId: String,
        serverFileName: String,
        targetFile: File,
        authToken: String?,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val base = BuildConfig.POCKETBASE_URL.trimEnd('/')
            val url = "$base/api/files/expenses/$expenseId/$serverFileName"
            val reqBuilder = Request.Builder().url(url).get()
            if (!authToken.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $authToken")
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        PocketBaseHttpException(resp.code, "خطا در دریافت تصویر رسید (${resp.code})")
                    )
                }
                val bytes = resp.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("پاسخ تصویر خالی است"))
                targetFile.parentFile?.mkdirs()
                targetFile.writeBytes(bytes)
                Result.success(targetFile)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed downloading expense receipt image", e)
            Result.failure(e)
        }
    }
}
