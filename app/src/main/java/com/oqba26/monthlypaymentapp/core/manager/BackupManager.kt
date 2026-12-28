package com.oqba26.monthlypaymentapp.core.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import com.oqba26.monthlypaymentapp.data.model.BackupData
import com.oqba26.monthlypaymentapp.data.repository.LocalPersonRepository
import com.oqba26.monthlypaymentapp.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import saman.zamani.persiandate.PersianDate
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class SnapshotStorageLocation {
    INTERNAL,
    EXTERNAL,
    BOTH
}

/**
 * اطلاعات یک نسخه‌ی پشتیبان خودکار (داخلی، خارجی یا هر دو)، برای نمایش در تنظیمات.
 */
data class SnapshotInfo(
    val file: File? = null,
    val externalUri: Uri? = null,
    val fileName: String = file?.name ?: "",
    val reason: String,
    val timestamp: Long,
    val personCount: Int,
    val paymentCount: Int,
    val expenseCount: Int = 0,
    val storageLocation: SnapshotStorageLocation = when {
        externalUri != null && file != null -> SnapshotStorageLocation.BOTH
        externalUri != null -> SnapshotStorageLocation.EXTERNAL
        else -> SnapshotStorageLocation.INTERNAL
    }
)

data class ExternalBackupConfigResult(
    val folderLabel: String,
    val existingSnapshotCount: Int,
    val initialBackupCreated: Boolean,
)

private data class ParsedSnapshotName(
    val reason: String,
    val timestamp: Long,
)

/**
 * تور نجات دوگانه (الگوی دستیار اصناف):
 * - نسخه داخلی در `filesDir/snapshots` (حداکثر [MAX_INTERNAL_SNAPSHOTS] نسخه)
 * - نسخه خارجی در پوشه انتخابی کاربر با استاندارد SAF (مثل `Documents/MonthlyPaymentAutoBackup`،
 *   حداکثر [MAX_EXTERNAL_SNAPSHOTS] نسخه) تا با حذف برنامه یا پاک‌کردن داده (Clear Data) باقی بماند.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localPersonRepository: LocalPersonRepository,
    private val settingsRepository: SettingsRepository,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val snapshotDir: File
        get() = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    suspend fun createSnapshot(reason: String): File? = withContext(Dispatchers.IO) {
        try {
            val data = localPersonRepository.getDataForBackup()
            if (data.persons.isEmpty() && data.payments.isEmpty() && data.expenses.isEmpty()) {
                return@withContext null
            }

            val nowTs = System.currentTimeMillis()
            val safeReason = sanitizeReason(reason)
            val payload = json.encodeToString(data)

            val internalFile = try {
                val file = File(snapshotDir, "$safeReason-$nowTs.json")
                file.writeText(payload)
                pruneOldInternalSnapshots()
                file
            } catch (e: Exception) {
                Log.e(TAG, "ساخت snapshot داخلی ناموفق بود", e)
                null
            }

            tryWriteExternalSnapshot(payload = payload, reason = safeReason, timestamp = nowTs)
            internalFile
        } catch (e: Exception) {
            Log.e(TAG, "ساخت snapshot ناموفق بود — عملیات اصلی ادامه می‌یابد", e)
            null
        }
    }

    suspend fun configureExternalBackupTree(treeUri: Uri): Result<ExternalBackupConfigResult> = withContext(Dispatchers.IO) {
        try {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
            } catch (e: SecurityException) {
                Log.w(TAG, "takePersistableUriPermission ناموفق بود یا دسترسی موقت است", e)
            }

            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val rootName = queryDisplayName(rootDocUri)
            val rootChildren = listSafChildren(treeUri, rootDocId)
            val directFileNames = rootChildren
                .filter { it.mimeType != DocumentsContract.Document.MIME_TYPE_DIR }
                .map { it.displayName }

            val usedDirectly = shouldUseSelectedFolderDirectly(rootName, directFileNames)
            val targetDirDocId = resolveExternalBackupDirDocId(treeUri = treeUri, createIfMissing = true)
                ?: return@withContext Result.failure(
                    IllegalStateException("امکان ایجاد یا دسترسی به پوشه $AUTO_BACKUP_FOLDER_NAME وجود ندارد.")
                )

            val folderLabel = buildFolderDisplayLabel(rootName, usedDirectly)
            settingsRepository.setAutoBackupTreeUri(treeUri.toString(), folderLabel)

            val existing = listExternalSnapshotsInDir(treeUri, targetDirDocId)
            var initialBackupCreated = false
            if (existing.isEmpty()) {
                val data = localPersonRepository.getDataForBackup()
                if (data.persons.isNotEmpty() || data.payments.isNotEmpty() || data.expenses.isNotEmpty()) {
                    val payload = json.encodeToString(data)
                    initialBackupCreated = writeExternalSnapshotToDir(
                        treeUri = treeUri,
                        targetDirDocId = targetDirDocId,
                        payload = payload,
                        reason = REASON_MANUAL,
                        timestamp = System.currentTimeMillis()
                    ) != null
                }
            }

            Result.success(
                ExternalBackupConfigResult(
                    folderLabel = folderLabel,
                    existingSnapshotCount = existing.size,
                    initialBackupCreated = initialBackupCreated
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "خطا در پیکربندی پوشه پشتیبان خارجی", e)
            Result.failure(e)
        }
    }

    suspend fun clearExternalBackupTree() = withContext(Dispatchers.IO) {
        settingsRepository.clearAutoBackupTreeUri()
    }

    /** لیست نسخه‌های موجود (داخلی + خارجی بدون تکرار)، جدیدترین اول. */
    suspend fun listSnapshots(): List<SnapshotInfo> = withContext(Dispatchers.IO) {
        val internalSnapshots = snapshotFiles().mapNotNull { file ->
            try {
                val data = json.decodeFromString<BackupData>(file.readText())
                val parsed = parseSnapshotFileName(file.name, file.lastModified())
                SnapshotInfo(
                    file = file,
                    externalUri = null,
                    fileName = file.name,
                    reason = parsed.reason,
                    timestamp = parsed.timestamp,
                    personCount = data.persons.size,
                    paymentCount = data.payments.size,
                    expenseCount = data.expenses.size,
                    storageLocation = SnapshotStorageLocation.INTERNAL
                )
            } catch (e: Exception) {
                Log.w(TAG, "snapshot داخلی خراب نادیده گرفته شد: ${file.name}", e)
                null
            }
        }
        val externalSnapshots = listExternalSnapshotsSafely()
        mergeSnapshots(internalSnapshots, externalSnapshots)
    }

    suspend fun restoreSnapshot(
        snapshot: SnapshotInfo,
        extraServerPersonIds: Set<String> = emptySet(),
        extraServerPaymentIds: Set<String> = emptySet(),
        extraServerExpenseIds: Set<String> = emptySet(),
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val rawText = readSnapshotText(snapshot) ?: return@withContext false
            val data = json.decodeFromString<BackupData>(rawText)
            createSnapshot(REASON_BEFORE_RESTORE)
            localPersonRepository.restoreBackup(
                backupData = data,
                extraServerPersonIds = extraServerPersonIds,
                extraServerPaymentIds = extraServerPaymentIds,
                extraServerExpenseIds = extraServerExpenseIds,
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "بازگردانی snapshot ناموفق بود: ${snapshot.fileName}", e)
            false
        }
    }

    private fun readSnapshotText(snapshot: SnapshotInfo): String? {
        snapshot.externalUri?.let { uri ->
            try {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    return it.readText()
                }
            } catch (e: Exception) {
                Log.w(TAG, "خواندن نسخه خارجی ناموفق بود، تلاش از حافظه داخلی: $uri", e)
            }
        }
        return snapshot.file?.let { file ->
            try {
                if (file.exists()) file.readText() else null
            } catch (e: Exception) {
                Log.w(TAG, "خواندن نسخه داخلی ناموفق بود: ${file.absolutePath}", e)
                null
            }
        }
    }

    private suspend fun tryWriteExternalSnapshot(
        payload: String,
        reason: String,
        timestamp: Long,
    ): Uri? {
        if (!settingsRepository.hasValidAutoBackupTreePermission(context)) return null
        val uriString = settingsRepository.getAutoBackupTreeUri() ?: return null
        return try {
            val treeUri = uriString.toUri()
            val targetDirDocId = resolveExternalBackupDirDocId(treeUri, createIfMissing = true) ?: return null
            val created = writeExternalSnapshotToDir(treeUri, targetDirDocId, payload, reason, timestamp)
            if (created != null) pruneOldExternalSnapshots(treeUri, targetDirDocId)
            created
        } catch (e: Exception) {
            Log.w(TAG, "ذخیره snapshot خارجی ناموفق بود (نسخه داخلی برقرار است)", e)
            null
        }
    }

    private fun writeExternalSnapshotToDir(
        treeUri: Uri,
        targetDirDocId: String,
        payload: String,
        reason: String,
        timestamp: Long,
    ): Uri? {
        val targetDirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, targetDirDocId)
        val fileName = buildExternalSnapshotFileName(reason, timestamp)
        val docUri = DocumentsContract.createDocument(
            context.contentResolver,
            targetDirUri,
            "application/json",
            fileName
        ) ?: return null

        context.contentResolver.openOutputStream(docUri, "wt")?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: context.contentResolver.openOutputStream(docUri)?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: return null

        return docUri
    }

    private suspend fun listExternalSnapshotsSafely(): List<SnapshotInfo> {
        if (!settingsRepository.hasValidAutoBackupTreePermission(context)) return emptyList()
        val uriString = settingsRepository.getAutoBackupTreeUri() ?: return emptyList()
        return try {
            val treeUri = uriString.toUri()
            val targetDirDocId = resolveExternalBackupDirDocId(treeUri, createIfMissing = false) ?: return emptyList()
            listExternalSnapshotsInDir(treeUri, targetDirDocId)
        } catch (e: Exception) {
            Log.w(TAG, "خطا در خواندن لیست نسخه‌های خارجی", e)
            emptyList()
        }
    }

    private fun listExternalSnapshotsInDir(treeUri: Uri, targetDirDocId: String): List<SnapshotInfo> {
        return listSafChildren(treeUri, targetDirDocId)
            .filter {
                it.mimeType != DocumentsContract.Document.MIME_TYPE_DIR &&
                    it.displayName.endsWith(".json", ignoreCase = true)
            }
            .mapNotNull { doc ->
                try {
                    val raw = context.contentResolver.openInputStream(doc.uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() } ?: return@mapNotNull null
                    val data = json.decodeFromString<BackupData>(raw)
                    val parsed = parseSnapshotFileName(doc.displayName, doc.lastModified)
                    SnapshotInfo(
                        file = null,
                        externalUri = doc.uri,
                        fileName = doc.displayName,
                        reason = parsed.reason,
                        timestamp = parsed.timestamp,
                        personCount = data.persons.size,
                        paymentCount = data.payments.size,
                        expenseCount = data.expenses.size,
                        storageLocation = SnapshotStorageLocation.EXTERNAL
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "snapshot خارجی نامعتبر نادیده گرفته شد: ${doc.displayName}", e)
                    null
                }
            }
    }

    private fun resolveExternalBackupDirDocId(treeUri: Uri, createIfMissing: Boolean): String? {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val rootName = queryDisplayName(rootDocUri) ?: return null
        val rootChildren = listSafChildren(treeUri, rootDocId)
        val directFiles = rootChildren
            .filter { it.mimeType != DocumentsContract.Document.MIME_TYPE_DIR }
            .map { it.displayName }

        if (shouldUseSelectedFolderDirectly(rootName, directFiles)) return rootDocId

        rootChildren.firstOrNull {
            it.mimeType == DocumentsContract.Document.MIME_TYPE_DIR &&
                it.displayName.equals(AUTO_BACKUP_FOLDER_NAME, ignoreCase = true)
        }?.let { return it.documentId }

        if (!createIfMissing) return null

        val createdUri = DocumentsContract.createDocument(
            context.contentResolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            AUTO_BACKUP_FOLDER_NAME
        ) ?: return null
        return DocumentsContract.getDocumentId(createdUri)
    }

    private fun pruneOldExternalSnapshots(treeUri: Uri, targetDirDocId: String) {
        try {
            val docs = listSafChildren(treeUri, targetDirDocId)
                .filter {
                    it.mimeType != DocumentsContract.Document.MIME_TYPE_DIR &&
                        isAutoBackupSnapshotFileName(it.displayName)
                }
                .sortedByDescending { parseSnapshotFileName(it.displayName, it.lastModified).timestamp }

            docs.drop(MAX_EXTERNAL_SNAPSHOTS).forEach { oldDoc ->
                try {
                    DocumentsContract.deleteDocument(context.contentResolver, oldDoc.uri)
                } catch (e: Exception) {
                    Log.w(TAG, "حذف snapshot خارجی قدیمی ناموفق بود: ${oldDoc.displayName}", e)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "خطا در پاک‌سازی snapshotهای خارجی قدیمی", e)
        }
    }

    private data class SafChildDoc(
        val documentId: String,
        val displayName: String,
        val mimeType: String,
        val lastModified: Long,
        val uri: Uri,
    )

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    } catch (e: Exception) {
        Log.w(TAG, "خواندن نام پوشه SAF ناموفق بود: $uri", e)
        null
    }

    private fun listSafChildren(treeUri: Uri, parentDocId: String): List<SafChildDoc> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val result = mutableListOf<SafChildDoc>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getString(idIdx) else null
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else ""
                val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                if (!docId.isNullOrBlank() && !name.isNullOrBlank()) {
                    result.add(
                        SafChildDoc(
                            documentId = docId,
                            displayName = name,
                            mimeType = mime,
                            lastModified = lastMod,
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        )
                    )
                }
            }
        }
        return result
    }

    private fun snapshotFiles(): List<File> =
        snapshotDir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    private fun pruneOldInternalSnapshots() {
        snapshotFiles().drop(MAX_INTERNAL_SNAPSHOTS).forEach { old ->
            old.delete()
        }
    }

    companion object {
        private const val TAG = "BackupManager"
        private const val DIR_NAME = "snapshots"
        private const val MAX_INTERNAL_SNAPSHOTS = 3
        private const val MAX_EXTERNAL_SNAPSHOTS = 10

        const val AUTO_BACKUP_FOLDER_NAME = "MonthlyPaymentAutoBackup"
        const val AUTO_BACKUP_FILE_PREFIX = "MonthlyPaymentAutoBackup"

        /** قبل از اولین ادغام داده‌ی سرور در هر اجرا. */
        const val REASON_BEFORE_SYNC = "before-sync"

        /** قبل از بازگردانی نسخه‌ی پشتیبان (دستی یا خودکار). */
        const val REASON_BEFORE_RESTORE = "before-restore"

        /** بعد از ارتقای نسخه‌ی اپ. */
        const val REASON_APP_UPGRADE = "app-upgrade"

        /** پشتیبان‌گیری دستی از تنظیمات یا پس از اتصال پوشه خارجی. */
        const val REASON_MANUAL = "manual"

        private val EXTERNAL_FILE_NAME_REGEX = Regex(
            "^MonthlyPaymentAutoBackup_(\\d{4}-\\d{2}-\\d{2})_(\\d{2}-\\d{2})_(.+)_(\\d{10,})$",
            RegexOption.IGNORE_CASE
        )
        private val EXTERNAL_SIMPLE_FILE_REGEX = Regex(
            "^MonthlyPaymentAutoBackup_(.+)_(\\d{10,})$",
            RegexOption.IGNORE_CASE
        )
        private val LEGACY_AUTO_BACKUP_REGEX = Regex(
            "^[A-Za-z0-9_-]+-\\d{10,}\\.json$",
            RegexOption.IGNORE_CASE
        )

        private fun sanitizeReason(reason: String): String =
            reason.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifBlank { REASON_MANUAL }

        private fun buildExternalSnapshotFileName(reason: String, timestamp: Long): String {
            val safeReason = sanitizeReason(reason)
            val pDate = PersianDate(timestamp)
            val year = pDate.shYear.toString().padStart(4, '0')
            val month = pDate.shMonth.toString().padStart(2, '0')
            val day = pDate.shDay.toString().padStart(2, '0')
            val hour = pDate.hour.toString().padStart(2, '0')
            val minute = pDate.minute.toString().padStart(2, '0')
            return "${AUTO_BACKUP_FILE_PREFIX}_$year-$month-${day}_$hour-${minute}_${safeReason}_$timestamp.json"
        }

        private fun parseSnapshotFileName(fileName: String, fallbackTimestamp: Long): ParsedSnapshotName {
            val baseName = if (fileName.endsWith(".json", ignoreCase = true)) fileName.dropLast(5) else fileName
            EXTERNAL_FILE_NAME_REGEX.matchEntire(baseName)?.let { match ->
                return ParsedSnapshotName(
                    reason = match.groupValues[3].ifBlank { "auto" },
                    timestamp = match.groupValues[4].toLongOrNull() ?: fallbackTimestamp
                )
            }
            EXTERNAL_SIMPLE_FILE_REGEX.matchEntire(baseName)?.let { match ->
                return ParsedSnapshotName(
                    reason = match.groupValues[1].ifBlank { "auto" },
                    timestamp = match.groupValues[2].toLongOrNull() ?: fallbackTimestamp
                )
            }
            val lastDash = baseName.lastIndexOf('-')
            if (lastDash > 0) {
                val ts = baseName.substring(lastDash + 1).toLongOrNull()
                if (ts != null) {
                    return ParsedSnapshotName(
                        reason = baseName.substring(0, lastDash).ifBlank { "auto" },
                        timestamp = ts
                    )
                }
            }
            return ParsedSnapshotName(reason = "auto", timestamp = fallbackTimestamp)
        }

        private fun isAutoBackupSnapshotFileName(fileName: String): Boolean =
            fileName.endsWith(".json", ignoreCase = true) && (
                fileName.startsWith("${AUTO_BACKUP_FILE_PREFIX}_", ignoreCase = true) ||
                    LEGACY_AUTO_BACKUP_REGEX.matches(fileName)
                )

        private fun shouldUseSelectedFolderDirectly(
            selectedFolderName: String?,
            childFileNames: List<String>,
        ): Boolean =
            selectedFolderName?.contains(AUTO_BACKUP_FOLDER_NAME, ignoreCase = true) == true ||
                childFileNames.any {
                    it.startsWith(AUTO_BACKUP_FILE_PREFIX, ignoreCase = true) &&
                        it.endsWith(".json", ignoreCase = true)
                }

        private fun buildFolderDisplayLabel(selectedFolderName: String?, usedDirectly: Boolean): String {
            val cleanName = selectedFolderName?.trim().orEmpty()
            return if (usedDirectly) {
                cleanName.ifBlank { AUTO_BACKUP_FOLDER_NAME }
            } else {
                if (cleanName.isNotBlank()) "$cleanName / $AUTO_BACKUP_FOLDER_NAME" else AUTO_BACKUP_FOLDER_NAME
            }
        }

        private fun mergeSnapshots(
            internalSnapshots: List<SnapshotInfo>,
            externalSnapshots: List<SnapshotInfo>,
        ): List<SnapshotInfo> {
            val merged = LinkedHashMap<Pair<Long, String>, SnapshotInfo>()
            for (ext in externalSnapshots) {
                merged.putIfAbsent(ext.timestamp to ext.reason, ext)
            }
            for (internal in internalSnapshots) {
                val key = internal.timestamp to internal.reason
                val existing = merged[key]
                if (existing != null) {
                    merged[key] = existing.copy(
                        file = internal.file,
                        storageLocation = SnapshotStorageLocation.BOTH
                    )
                } else {
                    merged[key] = internal
                }
            }
            return merged.values.sortedByDescending { it.timestamp }
        }

        fun buildDocumentsInitialUri(): Uri? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:Documents"
                )
            } else null

        @Suppress("UsePropertyAccessSyntax")
        fun copyBackupFolderNameToClipboard(context: Context) {
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
                clipboard.setPrimaryClip(ClipData.newPlainText(AUTO_BACKUP_FOLDER_NAME, AUTO_BACKUP_FOLDER_NAME))
            } catch (e: Exception) {
                Log.w(TAG, "کپی نام پوشه در کلیپ‌بورد ناموفق بود", e)
            }
        }

        fun showFolderPickerGuideToast(context: Context) {
            Toast.makeText(
                context,
                "نام پوشه $AUTO_BACKUP_FOLDER_NAME کپی شد؛ می‌توانید مستقیم پوشه Documents را انتخاب کنید تا زیرپوشه خودکار ساخته شود.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
