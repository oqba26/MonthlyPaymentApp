package com.oqba26.monthlypaymentapp.utils

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import io.ktor.client.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val releaseNotes: String,
    val isForceUpdate: Boolean = false,
    val adminOnly: Boolean = false,
    val targetDeviceId: String? = null,
)

sealed class DownloadState {
    data class Progress(val progress: Float) : DownloadState()
    data class Success(val file: File) : DownloadState()
    data class Error(val message: String) : DownloadState()
}

class UpdateManager(private val context: Context) {

    private val settingsRepository by lazy { SettingsRepository(context) }

    private val updateUrl = "https://git.mizbanplatform.ir/oqba26/MonthlyPaymentApp/raw/branch/main/update.json"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000L
            socketTimeoutMillis = 30_000L
            requestTimeoutMillis = 120_000L
        }
    }

    suspend fun checkForUpdate(
        isMasterDevice: Boolean? = null,
        currentDeviceId: String? = null,
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        cancelPendingSystemDownloads()
        if (!isNetworkAvailable()) return@withContext null

        try {
            val timestamp = System.currentTimeMillis()
            val urlWithParams = if (updateUrl.contains("?")) "$updateUrl&t=$timestamp" else "$updateUrl?t=$timestamp"

            val responseText: String = client.get(urlWithParams).bodyAsText()
            val updateInfo: UpdateInfo = json.decodeFromString(responseText)

            // بررسی فیلتر دسترسی آپدیت برای مدیر ارشد یا دستگاه خاص
            val isMaster = isMasterDevice ?: settingsRepository.isMasterDeviceFlow.first()
            if (updateInfo.adminOnly && !isMaster) {
                return@withContext null
            }

            val deviceId = currentDeviceId ?: getDeviceHardwareId(context)
            if (!updateInfo.targetDeviceId.isNullOrBlank() && !updateInfo.targetDeviceId.equals(deviceId, ignoreCase = true)) {
                return@withContext null
            }

            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val currentVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }

            if (updateInfo.versionCode > currentVersionCode) {
                return@withContext updateInfo
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("UpdateManager", "خطا در بررسی نسخه جدید", e)
        }
        null
    }

    fun downloadApk(url: String, fileName: String): Flow<DownloadState> = flow {
        try {
            if (!url.trim().startsWith("https://", ignoreCase = true)) {
                emit(DownloadState.Error("لینک دانلود به‌روزرسانی باید از نوع امن (HTTPS) باشد"))
                return@flow
            }
            val destinationFile = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                fileName
            )
            if (destinationFile.exists()) {
                destinationFile.delete()
            }

            client.prepareGet(url) {
                header(HttpHeaders.UserAgent, "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    emit(DownloadState.Error("خطا در دانلود فایل (کد ${response.status.value})"))
                    return@execute
                }

                val channel: ByteReadChannel = response.bodyAsChannel()
                val contentLength = response.contentLength() ?: -1L

                destinationFile.outputStream().use { output ->
                    val buffer = ByteArray(16384)
                    var bytesCopied = 0L
                    while (!channel.isClosedForRead) {
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        bytesCopied += read

                        if (contentLength > 0) {
                            val progress = bytesCopied.toFloat() / contentLength.toFloat()
                            emit(DownloadState.Progress(progress.coerceIn(0f, 1f)))
                        } else {
                            emit(DownloadState.Progress(0f))
                        }
                    }
                }
                emit(DownloadState.Progress(1f))
                emit(DownloadState.Success(destinationFile))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(DownloadState.Error(e.localizedMessage ?: "خطای ارتباط با سرور"))
        }
    }.flowOn(Dispatchers.IO)

    fun installApk(apkFile: File) {
        if (!apkFile.exists()) return

        try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("UpdateManager", "خطا در اجرای فایل نصب APK", e)
            Toast.makeText(context, "خطا در اجرای فایل نصب: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun openInBrowser(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w("UpdateManager", "خطا در بازکردن لینک در مرورگر", e)
        }
    }

    fun cancelPendingSystemDownloads() {
        try {
            val downloadManager = (context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager) ?: return
            val query = DownloadManager.Query()
            downloadManager.query(query)?.use { cursor ->
                val idIndex = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val titleIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                while (cursor.moveToNext()) {
                    if (idIndex != -1) {
                        val id = cursor.getLong(idIndex)
                        val title = if (titleIndex != -1) cursor.getString(titleIndex) ?: "" else ""
                        val status = if (statusIndex != -1) cursor.getInt(statusIndex) else -1
                        if (title.contains("به‌روزرسانی") || title.contains("MonthlyPaymentApp") || status == DownloadManager.STATUS_FAILED) {
                            downloadManager.remove(id)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("UpdateManager", "خطا در پاک‌سازی دانلودهای قبلی", e)
        }
    }

    fun close() {
        client.close()
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val activeNetwork = connectivityManager.getNetworkCapabilities(network) ?: return false
        return activeNetwork.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (
                activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                )
    }
}
