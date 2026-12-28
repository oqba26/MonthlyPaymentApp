@file:SuppressLint("UnsafeOptInUsageError")

package com.oqba26.monthlypaymentapp.data.remote

import android.annotation.SuppressLint

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.oqba26.monthlypaymentapp.data.model.ExpenseRecord
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord

@Serializable
data class PocketBaseListResponse<T>(
    val page: Int = 1,
    val perPage: Int = 500,
    val totalPages: Int = 1,
    val totalItems: Int = 0,
    val items: List<T> = emptyList(),
)

@Serializable
data class PocketBaseAuthResponse(
    val token: String,
    val record: JsonObject? = null,
)

@Serializable
data class PocketBaseConnectEvent(
    val clientId: String,
)

@Serializable
data class PocketBaseSubscribeRequest(
    val clientId: String,
    val subscriptions: List<String>,
)

@Serializable
data class PocketBaseRealtimeEvent(
    val event: String,
    val action: String = "",
    val recordJson: String = "",
)

class PocketBaseHttpException(
    val statusCode: Int,
    message: String,
) : RuntimeException(message) {
    val isAuthError: Boolean get() = statusCode == 401 || statusCode == 403
}

/**
 * کلاینت اختصاصی جهت ارتباط با APIهای REST و سیستم ریل‌تایم (SSE) بک‌اند PocketBase
 */
class PocketBaseClient(
    val baseUrl: String = POCKETBASE_DEFAULT_URL,
) {
    companion object {
        const val POCKETBASE_DEFAULT_URL = "https://pay.mizbanplatform.ir/"
        const val AUTH_COLLECTION = "pay_users"
        @PublishedApi
        internal const val TAG = "PocketBaseClient"

        fun escapeFilterValue(value: String): String =
            value.replace("\\", "\\\\").replace("'", "\\'")
    }

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    val httpClient = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 60000
            connectTimeoutMillis = 60000
            socketTimeoutMillis = 60000
        }
    }

    @Volatile
    var authToken: String? = null

    /**
     * ایجاد کاربر جدید در PocketBase
     */
    suspend fun createUser(
        collection: String = AUTH_COLLECTION,
        email: String,
        password: String
    ): String? {
        return try {
            val cleanBaseUrl = baseUrl.trimEnd('/')
            val url = "$cleanBaseUrl/api/collections/$collection/records"
            val response = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                setBody(
                    mapOf(
                        "email" to email,
                        "password" to password,
                        "passwordConfirm" to password
                    )
                )
            }
            if (!response.status.isSuccess()) {
                val errorText = response.bodyAsText()
                Log.e(TAG, "خطا در ساخت کاربر: $errorText")
                return null
            }
            val jsonText = response.bodyAsText()
            val parsed = json.parseToJsonElement(jsonText).jsonObject
            parsed["id"]?.jsonPrimitive?.content
        } catch (e: Exception) {
            Log.e(TAG, "خطا در ایجاد کاربر", e)
            null
        }
    }

    /**
     * احراز هویت با نام کاربری/ایمیل و رمز عبور
     */
    suspend fun authWithPassword(
        collection: String = AUTH_COLLECTION,
        identity: String,
        password: String
    ): PocketBaseAuthResponse {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val url = "$cleanBaseUrl/api/collections/$collection/auth-with-password"
        val response = httpClient.post(url) {
            contentType(ContentType.Application.Json)
            setBody(mapOf("identity" to identity, "password" to password))
        }

        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(response.status.value, "خطا در احراز هویت PocketBase: $errorText")
        }

        val authResp = response.bodyAsText()
        val parsed = json.decodeFromString<PocketBaseAuthResponse>(authResp)
        authToken = parsed.token
        return parsed
    }

    /**
     * تمدید توکن احراز هویت PocketBase پیش از انقضا
     */
    suspend fun authRefresh(collection: String = AUTH_COLLECTION): PocketBaseAuthResponse {
        val currentToken = authToken?.takeIf { it.isNotBlank() }
            ?: throw PocketBaseHttpException(401, "توکن احراز هویت برای تمدید موجود نیست")
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val url = "$cleanBaseUrl/api/collections/$collection/auth-refresh"
        val response = httpClient.post(url) {
            header(HttpHeaders.Authorization, "Bearer $currentToken")
        }

        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(
                response.status.value,
                "خطا در تمدید نشست PocketBase (${response.status.value}): $errorText"
            )
        }

        val parsed = json.decodeFromString<PocketBaseAuthResponse>(response.bodyAsText())
        authToken = parsed.token
        return parsed
    }

    /**
     * دریافت لیست رکوردها از یک کالکشن
     */
    suspend inline fun <reified T> getRecords(
        collectionName: String,
        page: Int = 1,
        perPage: Int = 500,
        filter: String? = null,
        sort: String? = null
    ): List<T> {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val response = httpClient.get("$cleanBaseUrl/api/collections/$collectionName/records") {
            parameter("page", page)
            parameter("perPage", perPage)
            if (!filter.isNullOrEmpty()) {
                parameter("filter", filter)
            }
            if (!sort.isNullOrEmpty()) {
                parameter("sort", sort)
            }
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }

        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            Log.e(TAG, "خطا در دریافت $collectionName: $errorText")
            throw PocketBaseHttpException(response.status.value, "خطا در دریافت $collectionName (${response.status.value}): $errorText")
        }

        val bodyText = response.bodyAsText()
        return json.decodeFromString<PocketBaseListResponse<T>>(bodyText).items
    }

    /**
     * دریافت تمام رکوردهای یک کالکشن با پیمایش کامل صفحات
     */
    suspend inline fun <reified T> getAllRecords(
        collectionName: String,
        perPage: Int = 500,
        filter: String? = null,
        sort: String? = null
    ): List<T> {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val allItems = mutableListOf<T>()
        var page = 1
        var totalPages = 1

        while (page <= totalPages) {
            val response = httpClient.get("$cleanBaseUrl/api/collections/$collectionName/records") {
                parameter("page", page)
                parameter("perPage", perPage)
                if (!filter.isNullOrEmpty()) {
                    parameter("filter", filter)
                }
                if (!sort.isNullOrEmpty()) {
                    parameter("sort", sort)
                }
                authToken?.let { token ->
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
            }

            if (!response.status.isSuccess()) {
                val errorText = response.bodyAsText()
                Log.e(TAG, "خطا در دریافت صفحه $page از $collectionName: $errorText")
                throw PocketBaseHttpException(response.status.value, "خطا در دریافت $collectionName (${response.status.value}): $errorText")
            }

            val (_, _, parsedTotalPages, _, items) = json.decodeFromString<PocketBaseListResponse<T>>(response.bodyAsText())
            allItems.addAll(items)
            totalPages = parsedTotalPages.coerceAtLeast(1)
            page++
        }

        return allItems
    }

    /**
     * ایجاد رکورد جدید در PocketBase
     */
    suspend inline fun <reified T> createRecord(
        collectionName: String,
        body: T
    ): T {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val url = "$cleanBaseUrl/api/collections/$collectionName/records"
        val response = httpClient.post(url) {
            contentType(ContentType.Application.Json)
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            setBody(body)
        }

        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(response.status.value, "خطا در ثبت رکورد $collectionName: $errorText")
        }

        val respText = response.bodyAsText()
        return json.decodeFromString<T>(respText)
    }

    /**
     * بروزرسانی رکورد بر اساس آی‌دی PocketBase
     */
    suspend inline fun <reified T> updateRecord(
        collectionName: String,
        pbRecordId: String,
        body: T
    ): T {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val url = "$cleanBaseUrl/api/collections/$collectionName/records/$pbRecordId"
        val response = httpClient.patch(url) {
            contentType(ContentType.Application.Json)
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            setBody(body)
        }

        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(response.status.value, "خطا در ویرایش رکورد $collectionName ($pbRecordId): $errorText")
        }

        val respText = response.bodyAsText()
        return json.decodeFromString<T>(respText)
    }

    /**
     * حذف رکورد
     */
    suspend fun deleteRecord(
        collectionName: String,
        pbRecordId: String
    ): Boolean {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val url = "$cleanBaseUrl/api/collections/$collectionName/records/$pbRecordId"
        val response = httpClient.delete(url) {
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        return response.status.isSuccess()
    }

    /**
     * حذف تمام رکوردهای مطابق فیلتر با پیمایش کامل صفحات.
     *
     * پس از حذف هر دسته، دوباره صفحه ۱ درخواست می‌شود چون با حذف رکوردها،
     * صفحات بعدی به صفحه ۱ شیفت می‌کنند. اگر در یک دور هیچ رکوردی حذف نشود،
     * حلقه با `false` خارج می‌شود تا از حلقه بی‌نهایت جلوگیری شود.
     */
    suspend fun deleteRecordByFilter(
        collectionName: String,
        filterQuery: String,
        perPage: Int = 500,
    ): Boolean {
        try {
            val cleanBaseUrl = baseUrl.trimEnd('/')
            var allDeleted = true
            val attemptedIds = mutableSetOf<String>()

            while (true) {
                val searchResp = httpClient.get("$cleanBaseUrl/api/collections/$collectionName/records") {
                    parameter("page", 1)
                    parameter("perPage", perPage)
                    parameter("filter", filterQuery)
                    authToken?.let { token ->
                        header(HttpHeaders.Authorization, "Bearer $token")
                    }
                }

                if (!searchResp.status.isSuccess()) {
                    Log.e(TAG, "خطا در جستجو برای حذف $collectionName ($filterQuery): ${searchResp.status.value}")
                    return false
                }

                val jsonText = searchResp.bodyAsText()
                val parsed = json.parseToJsonElement(jsonText).jsonObject
                val items = parsed["items"]?.jsonArray
                if (items.isNullOrEmpty()) {
                    return allDeleted
                }

                val remainingItems = items.mapNotNull { item ->
                    item.jsonObject["id"]?.jsonPrimitive?.content
                }.filter { it !in attemptedIds }

                if (remainingItems.isEmpty()) {
                    return false
                }

                var deletedInRound = 0
                for (pbId in remainingItems) {
                    attemptedIds.add(pbId)
                    val ok = deleteRecord(collectionName, pbId)
                    if (ok) {
                        deletedInRound++
                    } else {
                        allDeleted = false
                    }
                }

                if (deletedInRound == 0) {
                    return false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "خطا در حذف رکورد برای $collectionName ($filterQuery)", e)
            return false
        }
    }

    /**
     * آپسرت رکورد (اگر بر اساس فیلتر وجود داشت ویرایش می‌شود وگرنه ایجاد می‌شود).
     * در صورت تداخل همزمان هنگام ایجاد (خطای ۴۰۰ به علت ایجاد توسط دستگاه دیگر)،
     * دوباره جستجو کرده و به‌روزرسانی را انجام می‌دهد.
     */
    suspend inline fun <reified T> upsertRecord(
        collectionName: String,
        filterQuery: String,
        body: T
    ) {
        try {
            val cleanBaseUrl = baseUrl.trimEnd('/')
            val existingPbId = findFirstRecordIdByFilter(cleanBaseUrl, collectionName, filterQuery)
            if (existingPbId != null) {
                updateRecord(collectionName, existingPbId, body)
                return
            }

            try {
                createRecord(collectionName, body)
            } catch (createError: PocketBaseHttpException) {
                if (createError.statusCode == 400) {
                    val racedId = findFirstRecordIdByFilter(cleanBaseUrl, collectionName, filterQuery)
                    if (racedId != null) {
                        updateRecord(collectionName, racedId, body)
                        return
                    }
                }
                throw createError
            }
        } catch (e: Exception) {
            Log.e(TAG, "خطا در upsert برای $collectionName ($filterQuery)", e)
            throw e
        }
    }

    @PublishedApi
    internal suspend fun findFirstRecordIdByFilter(
        cleanBaseUrl: String,
        collectionName: String,
        filterQuery: String,
    ): String? {
        val searchResp = httpClient.get("$cleanBaseUrl/api/collections/$collectionName/records") {
            parameter("page", 1)
            parameter("perPage", 1)
            parameter("filter", filterQuery)
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }

        if (!searchResp.status.isSuccess()) {
            val errorText = searchResp.bodyAsText()
            throw PocketBaseHttpException(
                searchResp.status.value,
                "خطا در جستجوی رکورد $collectionName (${searchResp.status.value}): $errorText"
            )
        }

        val parsed = json.parseToJsonElement(searchResp.bodyAsText()).jsonObject
        val items = parsed["items"]?.jsonArray
        return items?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
    }

    /**
     * اتصال ریل‌تایم SSE با جزئیات رویداد و محتوا
     */
    fun listenRealtimeEvents(subscriptions: List<String>): Flow<PocketBaseRealtimeEvent> = flow {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        while (true) {
            try {
                httpClient.prepareGet("$cleanBaseUrl/api/realtime") {
                    header("Accept", "text/event-stream")
                    authToken?.let { token ->
                        header(HttpHeaders.Authorization, "Bearer $token")
                    }
                    timeout {
                        requestTimeoutMillis = HttpTimeout.INFINITE_TIMEOUT_MS
                        socketTimeoutMillis = HttpTimeout.INFINITE_TIMEOUT_MS
                    }
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        val errorText = response.bodyAsText()
                        throw PocketBaseHttpException(response.status.value, "خطا در اتصال ریل‌تایم (${response.status.value}): $errorText")
                    }
                    val channel: ByteReadChannel = response.bodyAsChannel()
                    var currentEvent = ""

                    while (!channel.isClosedForRead) {
                        val line = channel.readUTF8Line() ?: break
                        val trimmed = line.trim()
                        if (trimmed.startsWith("event:")) {
                            currentEvent = trimmed.substringAfter("event:").trim()
                        } else if (trimmed.startsWith("data:")) {
                            val dataJson = trimmed.substringAfter("data:").trim()
                            if (currentEvent == "PB_CONNECT") {
                                val (clientId) = json.decodeFromString<PocketBaseConnectEvent>(dataJson)
                                subscribeRealtime(cleanBaseUrl, clientId, subscriptions)
                                Log.d(TAG, "اتصال ریل‌تایم برقرار شد. ClientId: $clientId")
                                emit(PocketBaseRealtimeEvent(event = "PB_CONNECT"))
                            } else if (currentEvent.isNotEmpty()) {
                                var action = ""
                                var recordJson = ""
                                try {
                                    val parsed = json.parseToJsonElement(dataJson).jsonObject
                                    action = parsed["action"]?.jsonPrimitive?.content ?: ""
                                    recordJson = parsed["record"]?.toString() ?: ""
                                } catch (e: Exception) {
                                    Log.w(TAG, "خطا در پارس dataJson ریل‌تایم: $dataJson", e)
                                }
                                emit(
                                    PocketBaseRealtimeEvent(
                                        event = currentEvent,
                                        action = action,
                                        recordJson = recordJson
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "خطا در ریل‌تایم PocketBase، تلاش مجدد...", e)
            }
            delay(3.seconds)
        }
    }

    private val uploadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    /**
     * ثبت/بروزرسانی پرداخت در PocketBase بدون پاک‌کردن تصویر رسید قبلی (`encodeDefaults=true` باعث
     * ارسال `receiptImage: null` می‌شد). اگر [receiptImageFile] وجود داشته باشد و هنوز در سرور آپلود
     * نشده باشد، به‌صورت `multipart/form-data` آپلود می‌شود و رکورد کامل سرور برمی‌گردد.
     */
    suspend fun upsertPayment(
        payment: PaymentRecord,
        receiptImageFile: File? = null,
    ): PaymentRecord {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val safeId = escapeFilterValue(payment.id)
        val existing = getRecords<PaymentRecord>("payments", filter = "id='$safeId'")
        val existingId = existing.firstOrNull()?.id
        val shouldUploadFile = receiptImageFile != null &&
            receiptImageFile.exists() &&
            receiptImageFile.length() > 0L &&
            payment.receiptImage.isNullOrBlank()

        if (shouldUploadFile) {
            val uploadFile = receiptImageFile ?: error("receiptImageFile unexpectedly null")
            return withContext(Dispatchers.IO) {
                val formBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
                if (existingId == null) {
                    formBuilder.addFormDataPart("id", payment.id)
                }
                formBuilder.addFormDataPart("personId", payment.personId)
                formBuilder.addFormDataPart("amount", payment.amount.toString())
                formBuilder.addFormDataPart("shamsiYear", payment.shamsiYear.toString())
                formBuilder.addFormDataPart("shamsiMonth", payment.shamsiMonth.toString())
                formBuilder.addFormDataPart("timestamp", payment.timestamp.toString())
                formBuilder.addFormDataPart("description", payment.description ?: "")
                formBuilder.addFormDataPart("category", payment.category)
                formBuilder.addFormDataPart("paymentMethod", payment.paymentMethod)
                payment.createdAt?.let { formBuilder.addFormDataPart("createdAt", it.toString()) }
                payment.receiptRrn?.let { formBuilder.addFormDataPart("receiptRrn", it) }
                payment.receiptTrace?.let { formBuilder.addFormDataPart("receiptTrace", it) }
                payment.receiptDateTime?.let { formBuilder.addFormDataPart("receiptDateTime", it) }
                payment.receiptCard?.let { formBuilder.addFormDataPart("receiptCard", it) }
                payment.receiptAmountRial?.let { formBuilder.addFormDataPart("receiptAmountRial", it.toString()) }
                payment.receiptTerminalId?.let { formBuilder.addFormDataPart("receiptTerminalId", it) }
                formBuilder.addFormDataPart("receiptVerified", payment.receiptVerified.toString())
                formBuilder.addFormDataPart(
                    "receiptImage",
                    uploadFile.name,
                    uploadFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                )

                val url = if (existingId != null) {
                    "$cleanBaseUrl/api/collections/payments/records/$existingId"
                } else {
                    "$cleanBaseUrl/api/collections/payments/records"
                }
                val reqBuilder = Request.Builder().url(url)
                authToken?.let { token -> reqBuilder.header("Authorization", "Bearer $token") }
                if (existingId != null) reqBuilder.patch(formBuilder.build()) else reqBuilder.post(formBuilder.build())

                uploadClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw PocketBaseHttpException(
                            resp.code,
                            "خطا در ثبت پرداخت همراه با رسید (${resp.code}): $raw"
                        )
                    }
                    json.decodeFromString<PaymentRecord>(raw)
                }
            }
        }

        // ارسال JSON بدون کلید `receiptImage` تا فایل آپلودشده قبلی در سرور پاک نشود
        val bodyJson = buildJsonObject {
            if (existingId == null) put("id", payment.id)
            put("personId", payment.personId)
            put("amount", payment.amount)
            put("shamsiYear", payment.shamsiYear)
            put("shamsiMonth", payment.shamsiMonth)
            put("timestamp", payment.timestamp)
            put("description", payment.description ?: "")
            put("category", payment.category)
            put("paymentMethod", payment.paymentMethod)
            payment.createdAt?.let { put("createdAt", it) }
            payment.receiptRrn?.let { put("receiptRrn", it) }
            payment.receiptTrace?.let { put("receiptTrace", it) }
            payment.receiptDateTime?.let { put("receiptDateTime", it) }
            payment.receiptCard?.let { put("receiptCard", it) }
            payment.receiptAmountRial?.let { put("receiptAmountRial", it) }
            payment.receiptTerminalId?.let { put("receiptTerminalId", it) }
            put("receiptVerified", payment.receiptVerified)
        }

        val url = if (existingId != null) {
            "$cleanBaseUrl/api/collections/payments/records/$existingId"
        } else {
            "$cleanBaseUrl/api/collections/payments/records"
        }
        val response = if (existingId != null) {
            httpClient.patch(url) {
                contentType(ContentType.Application.Json)
                authToken?.let { token -> header(HttpHeaders.Authorization, "Bearer $token") }
                setBody(bodyJson)
            }
        } else {
            httpClient.post(url) {
                contentType(ContentType.Application.Json)
                authToken?.let { token -> header(HttpHeaders.Authorization, "Bearer $token") }
                setBody(bodyJson)
            }
        }
        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(
                response.status.value,
                "خطا در ثبت پرداخت (${response.status.value}): $errorText"
            )
        }
        return json.decodeFromString<PaymentRecord>(response.bodyAsText())
    }

    /**
     * ثبت/بروزرسانی خرج‌کرد در PocketBase بدون پاک‌کردن تصویر رسید قبلی.
     * در صورت وجود [receiptImageFile] و نبود `receiptImage` در سرور، فایل به‌صورت `multipart/form-data` آپلود می‌شود.
     */
    suspend fun upsertExpense(
        expense: ExpenseRecord,
        receiptImageFile: File? = null,
    ): ExpenseRecord {
        val cleanBaseUrl = baseUrl.trimEnd('/')
        val safeId = escapeFilterValue(expense.id)
        val existing = getRecords<ExpenseRecord>("expenses", filter = "id='$safeId'")
        val existingId = existing.firstOrNull()?.id
        val shouldUploadFile = receiptImageFile != null &&
            receiptImageFile.exists() &&
            receiptImageFile.length() > 0L &&
            expense.receiptImage.isNullOrBlank()

        if (shouldUploadFile) {
            val uploadFile = receiptImageFile ?: error("receiptImageFile unexpectedly null")
            return withContext(Dispatchers.IO) {
                val formBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
                if (existingId == null) {
                    formBuilder.addFormDataPart("id", expense.id)
                }
                formBuilder.addFormDataPart("title", expense.title)
                formBuilder.addFormDataPart("amount", expense.amount.toString())
                formBuilder.addFormDataPart("expenseType", expense.expenseType)
                formBuilder.addFormDataPart("paymentMethod", expense.paymentMethod)
                formBuilder.addFormDataPart("description", expense.description ?: "")
                formBuilder.addFormDataPart("shamsiYear", expense.shamsiYear.toString())
                formBuilder.addFormDataPart("shamsiMonth", expense.shamsiMonth.toString())
                formBuilder.addFormDataPart("timestamp", expense.timestamp.toString())
                expense.createdAt?.let { formBuilder.addFormDataPart("createdAt", it.toString()) }
                expense.receiptKind?.let { formBuilder.addFormDataPart("receiptKind", it) }
                expense.receiptRrn?.let { formBuilder.addFormDataPart("receiptRrn", it) }
                expense.receiptTrace?.let { formBuilder.addFormDataPart("receiptTrace", it) }
                expense.receiptDateTime?.let { formBuilder.addFormDataPart("receiptDateTime", it) }
                expense.receiptCard?.let { formBuilder.addFormDataPart("receiptCard", it) }
                expense.receiptAmountRial?.let { formBuilder.addFormDataPart("receiptAmountRial", it.toString()) }
                expense.receiptTerminalId?.let { formBuilder.addFormDataPart("receiptTerminalId", it) }
                expense.receiptBankName?.let { formBuilder.addFormDataPart("receiptBankName", it) }
                expense.receiptCounterparty?.let { formBuilder.addFormDataPart("receiptCounterparty", it) }
                formBuilder.addFormDataPart("receiptVerified", expense.receiptVerified.toString())
                formBuilder.addFormDataPart(
                    "receiptImage",
                    uploadFile.name,
                    uploadFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                )

                val url = if (existingId != null) {
                    "$cleanBaseUrl/api/collections/expenses/records/$existingId"
                } else {
                    "$cleanBaseUrl/api/collections/expenses/records"
                }
                val reqBuilder = Request.Builder().url(url)
                authToken?.let { token -> reqBuilder.header("Authorization", "Bearer $token") }
                if (existingId != null) reqBuilder.patch(formBuilder.build()) else reqBuilder.post(formBuilder.build())

                uploadClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw PocketBaseHttpException(
                            resp.code,
                            "خطا در ثبت خرج‌کرد همراه با رسید (${resp.code}): $raw"
                        )
                    }
                    json.decodeFromString<ExpenseRecord>(raw)
                }
            }
        }

        val bodyJson = buildJsonObject {
            if (existingId == null) put("id", expense.id)
            put("title", expense.title)
            put("amount", expense.amount)
            put("expenseType", expense.expenseType)
            put("paymentMethod", expense.paymentMethod)
            put("description", expense.description ?: "")
            put("shamsiYear", expense.shamsiYear)
            put("shamsiMonth", expense.shamsiMonth)
            put("timestamp", expense.timestamp)
            expense.createdAt?.let { put("createdAt", it) }
            expense.receiptKind?.let { put("receiptKind", it) }
            expense.receiptRrn?.let { put("receiptRrn", it) }
            expense.receiptTrace?.let { put("receiptTrace", it) }
            expense.receiptDateTime?.let { put("receiptDateTime", it) }
            expense.receiptCard?.let { put("receiptCard", it) }
            expense.receiptAmountRial?.let { put("receiptAmountRial", it) }
            expense.receiptTerminalId?.let { put("receiptTerminalId", it) }
            expense.receiptBankName?.let { put("receiptBankName", it) }
            expense.receiptCounterparty?.let { put("receiptCounterparty", it) }
            put("receiptVerified", expense.receiptVerified)
        }

        val url = if (existingId != null) {
            "$cleanBaseUrl/api/collections/expenses/records/$existingId"
        } else {
            "$cleanBaseUrl/api/collections/expenses/records"
        }
        val response = if (existingId != null) {
            httpClient.patch(url) {
                contentType(ContentType.Application.Json)
                authToken?.let { token -> header(HttpHeaders.Authorization, "Bearer $token") }
                setBody(bodyJson)
            }
        } else {
            httpClient.post(url) {
                contentType(ContentType.Application.Json)
                authToken?.let { token -> header(HttpHeaders.Authorization, "Bearer $token") }
                setBody(bodyJson)
            }
        }
        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(
                response.status.value,
                "خطا در ثبت خرج‌کرد (${response.status.value}): $errorText"
            )
        }
        return json.decodeFromString<ExpenseRecord>(response.bodyAsText())
    }

    private suspend fun subscribeRealtime(cleanBaseUrl: String, clientId: String, subscriptions: List<String>) {
        val url = "$cleanBaseUrl/api/realtime"
        val response = httpClient.post(url) {
            contentType(ContentType.Application.Json)
            authToken?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            setBody(PocketBaseSubscribeRequest(clientId = clientId, subscriptions = subscriptions))
        }
        if (!response.status.isSuccess()) {
            val errorText = response.bodyAsText()
            throw PocketBaseHttpException(response.status.value, "خطا در ثبت اشتراک ریل‌تایم (${response.status.value}): $errorText")
        }
    }
}
