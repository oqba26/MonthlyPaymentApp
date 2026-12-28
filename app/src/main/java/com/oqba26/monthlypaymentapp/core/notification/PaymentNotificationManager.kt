package com.oqba26.monthlypaymentapp.core.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.oqba26.monthlypaymentapp.MainActivity
import com.oqba26.monthlypaymentapp.R
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.utils.formatNumberAsPersian
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianDateTime
import com.oqba26.monthlypaymentapp.utils.formatTimestampToPersianTime
import com.oqba26.monthlypaymentapp.utils.getPersianMonthName
import com.oqba26.monthlypaymentapp.utils.toPersianDigits
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class PaymentAlertItem(
    val paymentId: String,
    val personId: String,
    val personName: String,
    val amount: Double,
    val shamsiYear: Int,
    val shamsiMonth: Int,
    val category: String,
    val timestamp: Long,
    val description: String?,
    val paymentMethod: String,
)

@Singleton
class PaymentNotificationManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    companion object {
        const val CHANNEL_PAYMENT_ALERTS = "payment_alerts_channel"
        const val OLD_FOREGROUND_SERVICE_NOTIFICATION_ID = 9001
        const val SUMMARY_NOTIFICATION_ID = 9002
        const val GROUP_KEY_PAYMENTS = "com.oqba26.monthlypaymentapp.PAYMENT_ALERTS"

        private const val EXTRA_PAYMENT_IDS = "extra_payment_ids"
        private const val EXTRA_PAYMENT_LINES = "extra_payment_lines"
        private const val EXTRA_TOTAL_AMOUNT = "extra_total_amount"
        private const val EXTRA_PERSON_NAME = "extra_person_name"
        private const val MAX_INBOX_LINES = 6
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createNotificationChannels()
        try {
            notificationManager.cancel(OLD_FOREGROUND_SERVICE_NOTIFICATION_ID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notificationManager.deleteNotificationChannel("realtime_sync_channel")
            }
        } catch (e: Exception) {
            android.util.Log.w("PaymentNotifManager", "خطا در پاک‌سازی کانال/نوتیفیکیشن قدیمی", e)
        }
    }

    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alertSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val alertChannel = NotificationChannel(
                CHANNEL_PAYMENT_ALERTS,
                "اعلان‌های پرداخت جدید",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "اطلاع‌رسانی هنگام ثبت پرداخت‌های جدید توسط اوپراتورها"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
                setSound(alertSound, audioAttributes)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(alertChannel)
        }
    }

    fun showGroupedPaymentNotifications(items: List<PaymentAlertItem>) {
        if (items.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        val activeList = try {
            notificationManager.activeNotifications.toList()
        } catch (e: Exception) {
            android.util.Log.w("PaymentNotifManager", "خواندن نوتیفیکیشن‌های فعال ناموفق بود", e)
            emptyList()
        }

        val groupedByPerson = items.groupBy(PaymentAlertItem::personId)
        var alertedAny = false
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        groupedByPerson.forEach { (personId, rawPersonItems) ->
            val sortedItems = rawPersonItems.sortedWith(
                compareBy<PaymentAlertItem> { it.shamsiYear }
                    .thenBy { it.shamsiMonth }
                    .thenBy { it.timestamp },
            )
            val personName = sortedItems.last().personName.ifBlank { "مشتری" }
            val notifId = personNotificationId(personId)

            val existingActive = activeList.firstOrNull { it.id == notifId }?.notification
            val existingExtras = existingActive?.extras
            val existingIds = existingExtras?.getStringArrayList(EXTRA_PAYMENT_IDS).orEmpty()
            val existingLines = existingExtras?.getStringArrayList(EXTRA_PAYMENT_LINES).orEmpty()
            val existingTotal = existingExtras?.getDouble(EXTRA_TOTAL_AMOUNT, 0.0) ?: 0.0

            val brandNewItems = sortedItems.filter { it.paymentId !in existingIds }
            if (brandNewItems.isEmpty()) return@forEach

            val newLines = brandNewItems.map(::formatPaymentLine)
            val allIds = ArrayList(existingIds + brandNewItems.map(PaymentAlertItem::paymentId))
            val allLines = ArrayList(existingLines + newLines)
            val totalAmount = existingTotal + brandNewItems.sumOf(PaymentAlertItem::amount)
            val totalFormatted = formatNumberAsPersian(totalAmount.toLong())

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("PERSON_ID", personId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val extrasBundle = Bundle().apply {
                putStringArrayList(EXTRA_PAYMENT_IDS, allIds)
                putStringArrayList(EXTRA_PAYMENT_LINES, allLines)
                putDouble(EXTRA_TOTAL_AMOUNT, totalAmount)
                putString(EXTRA_PERSON_NAME, personName)
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_PAYMENT_ALERTS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setGroup(GROUP_KEY_PAYMENTS)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .addExtras(extrasBundle)
                .setOnlyAlertOnce(alertedAny)

            if (!alertedAny) {
                builder
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setSound(soundUri)
                    .setVibrate(longArrayOf(0, 500, 200, 500))
                alertedAny = true
            }

            if (allLines.size == 1) {
                val singleItem = brandNewItems.first()
                val formattedDateTime = formatTimestampToPersianDateTime(singleItem.timestamp)
                val singleLine = allLines.first()
                val fullText = buildString {
                    append(singleLine)
                    append("\nزمان ثبت: ")
                    append(formattedDateTime)
                    if (!singleItem.description.isNullOrBlank()) {
                        append("\n(")
                        append(singleItem.description)
                        append(')')
                    }
                }
                builder
                    .setContentTitle("ثبت پرداخت جدید: $personName")
                    .setContentText(singleLine)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
            } else {
                val countPersian = allLines.size.toPersianDigits()
                val inboxStyle = NotificationCompat.InboxStyle()
                    .setBigContentTitle("$personName — $countPersian پرداخت ($totalFormatted تومان)")
                val visibleLines = if (allLines.size > MAX_INBOX_LINES) {
                    allLines.takeLast(MAX_INBOX_LINES)
                } else {
                    allLines
                }
                visibleLines.forEach { line -> inboxStyle.addLine(line) }
                if (allLines.size > MAX_INBOX_LINES) {
                    val hiddenCount = (allLines.size - MAX_INBOX_LINES).toPersianDigits()
                    inboxStyle.setSummaryText("و $hiddenCount پرداخت دیگر • جمع کل: $totalFormatted تومان")
                } else {
                    inboxStyle.setSummaryText("جمع کل: $totalFormatted تومان")
                }

                builder
                    .setContentTitle("$personName ($countPersian پرداخت جدید)")
                    .setContentText("جمع: $totalFormatted تومان")
                    .setNumber(allLines.size)
                    .setStyle(inboxStyle)
            }

            notificationManager.notify(notifId, builder.build())
        }

        if (alertedAny) {
            postGroupSummaryIfNeeded()
        }
    }

    private fun postGroupSummaryIfNeeded() {
        val childNotifications = try {
            notificationManager.activeNotifications.filter { sbn ->
                sbn.id != SUMMARY_NOTIFICATION_ID &&
                    sbn.id >= 10_000 &&
                    sbn.notification.group == GROUP_KEY_PAYMENTS
            }
        } catch (e: Exception) {
            android.util.Log.w("PaymentNotifManager", "خواندن نوتیفیکیشن‌های گروهی فعال ناموفق بود", e)
            emptyList()
        }

        if (childNotifications.size < 2) return

        val summaryLines = childNotifications.mapNotNull { sbn ->
            val extras = sbn.notification.extras
            val name = extras?.getString(EXTRA_PERSON_NAME) ?: return@mapNotNull null
            val linesCount = extras.getStringArrayList(EXTRA_PAYMENT_LINES)?.size ?: 1
            val total = extras.getDouble(EXTRA_TOTAL_AMOUNT, 0.0)
            val totalStr = formatNumberAsPersian(total.toLong())
            if (linesCount > 1) {
                "$name: ${linesCount.toPersianDigits()} پرداخت ($totalStr تومان)"
            } else {
                "$name: $totalStr تومان"
            }
        }
        val grandTotal = childNotifications.sumOf {
            it.notification.extras?.getDouble(EXTRA_TOTAL_AMOUNT, 0.0) ?: 0.0
        }
        val grandTotalStr = formatNumberAsPersian(grandTotal.toLong())
        val peopleCountStr = childNotifications.size.toPersianDigits()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("پرداخت‌های جدید ($peopleCountStr نفر)")
            .setSummaryText("مجموع کل: $grandTotalStr تومان")
        summaryLines.take(MAX_INBOX_LINES).forEach { inboxStyle.addLine(it) }

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_PAYMENT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("پرداخت‌های جدید ($peopleCountStr نفر)")
            .setContentText("مجموع کل: $grandTotalStr تومان")
            .setStyle(inboxStyle)
            .setGroup(GROUP_KEY_PAYMENTS)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
    }

    private fun personNotificationId(personId: String): Int =
        10_000 + (personId.hashCode() and 0x0FFFFFFF)

    private fun formatPaymentLine(item: PaymentAlertItem): String {
        val amountStr = formatNumberAsPersian(item.amount.toLong())
        val methodLabel = PaymentMethod.fromCode(item.paymentMethod).shortTitle
        val periodLabel = if (item.category == "mosque") {
            "کمک به مسجد (${formatTimestampToPersianTime(item.timestamp)})"
        } else {
            "${getPersianMonthName(item.shamsiMonth)} ${item.shamsiYear.toPersianDigits()}"
        }
        return "$periodLabel — $amountStr تومان ($methodLabel)"
    }
}
