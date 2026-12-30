@file:Suppress("unused")

package com.oqba26.monthlypaymentapp.utils

import java.text.SimpleDateFormat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import saman.zamani.persiandate.PersianDate
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val CYCLE_START_DAY = 28
const val OFFICIAL_START_YEAR = 1405
const val OFFICIAL_START_MONTH = 1
const val OFFICIAL_START_PERIOD_KEY = OFFICIAL_START_YEAR * 100 + OFFICIAL_START_MONTH

data class YearMonthPeriod(
    val year: Int,
    val month: Int
) : Comparable<YearMonthPeriod> {
    val periodKey: Int
        get() = year * 100 + month

    fun toStorageKey(): String = "$year-${month.toString().padStart(2, '0')}"

    fun next(): YearMonthPeriod =
        if (month == 12) YearMonthPeriod(year + 1, 1)
        else YearMonthPeriod(year, month + 1)

    fun formatLabel(includeYear: Boolean): String =
        if (includeYear) "${getPersianMonthName(month)} ${year.toString().toPersianDigits()}"
        else getPersianMonthName(month)

    override fun compareTo(other: YearMonthPeriod): Int {
        val yearCmp = year.compareTo(other.year)
        return if (yearCmp != 0) yearCmp else month.compareTo(other.month)
    }

    companion object {
        fun fromPeriodKey(periodKey: Int): YearMonthPeriod =
            YearMonthPeriod(year = periodKey / 100, month = periodKey % 100)
    }
}

fun enumerateYearMonthPeriods(
    fromYear: Int,
    fromMonth: Int,
    toYear: Int,
    toMonth: Int
): List<YearMonthPeriod> {
    val start = YearMonthPeriod(fromYear, fromMonth.coerceIn(1, 12))
    val end = YearMonthPeriod(toYear, toMonth.coerceIn(1, 12))
    if (start > end) return emptyList()
    val result = mutableListOf<YearMonthPeriod>()
    var cursor = start
    while (cursor <= end) {
        result += cursor
        cursor = cursor.next()
    }
    return result
}

fun encodeCommitmentHistory(history: Map<Int, Double>): String {
    if (history.isEmpty()) return "{}"
    val rawMap = history.entries
        .filter { it.key > 0 && it.value > 0.0 }
        .sortedBy { it.key }
        .associate { (periodKey, amount) ->
            YearMonthPeriod.fromPeriodKey(periodKey).toStorageKey() to amount
        }
    return cycleOverridesJson.encodeToString(rawMap)
}

fun decodeCommitmentHistory(raw: String): Map<Int, Double> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val parsed = cycleOverridesJson.decodeFromString<Map<String, Double>>(raw)
        parsed.mapNotNull { (keyStr, amount) ->
            val key = parseCollectionCycleKeyOrNull(keyStr) ?: return@mapNotNull null
            if (amount <= 0.0) null else (key.startYear * 100 + key.startMonth) to amount
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }
}

private val cycleOverridesJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

fun getCurrentShamsiYear(): Int = PersianDate().shYear
fun getCurrentShamsiMonth(): Int = PersianDate().shMonth
fun getCurrentShamsiDay(): Int = PersianDate().shDay

fun getDayBoundsMillis(referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply {
        timeInMillis = referenceMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = cal.timeInMillis
    cal.add(Calendar.DAY_OF_MONTH, 1)
    val end = cal.timeInMillis
    return start to end
}

fun getYesterdayBoundsMillis(referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply {
        timeInMillis = referenceMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayStart = cal.timeInMillis
    cal.add(Calendar.DAY_OF_MONTH, -1)
    val yesterdayStart = cal.timeInMillis
    return yesterdayStart to todayStart
}

fun formatTimestampToPersianDate(timestamp: Long): String {
    val persianDate = PersianDate(Date(timestamp))
    val year = persianDate.shYear.toString().toPersianDigits()
    val month = persianDate.shMonth.toString().padStart(2, '0').toPersianDigits()
    val day = persianDate.shDay.toString().padStart(2, '0').toPersianDigits()
    return "$year/$month/$day"
}

fun formatTimestampToPersianTime(timestamp: Long): String {
    val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
    val timeString = timeFormat.format(Date(timestamp))
    return timeString.toPersianDigits()
}

fun formatTimestampToPersianDateTime(timestamp: Long): String {
    val date = formatTimestampToPersianDate(timestamp)
    val time = formatTimestampToPersianTime(timestamp)
    return "$date، ساعت $time"
}

private val persianDateTimeInDescriptionRegex = Regex(
    """[\u06F0-\u06F9\u0660-\u06690-9]{4}/[\u06F0-\u06F9\u0660-\u06690-9]{1,2}/[\u06F0-\u06F9\u0660-\u06690-9]{1,2}\s*[،,]?\s*ساعت\s*[\u06F0-\u06F9\u0660-\u06690-9]{1,2}:[\u06F0-\u06F9\u0660-\u06690-9]{2}"""
)

fun getShamsiMonthLength(year: Int, month: Int): Int {
    val safeMonth = month.coerceIn(1, 12)
    return PersianDate().getMonthDays(year, safeMonth)
}

fun shamsiDateTimeToEpochMillis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int = 0
): Long {
    val safeMonth = month.coerceIn(1, 12)
    val maxDay = getShamsiMonthLength(year, safeMonth)
    val safeDay = day.coerceIn(1, maxDay)
    val safeHour = hour.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)
    val safeSecond = second.coerceIn(0, 59)
    return PersianDate()
        .initJalaliDate(year, safeMonth, safeDay, safeHour, safeMinute, safeSecond)
        .toDate()
        .time
}

fun replaceDateTimeInDescription(description: String, newTimestampMillis: Long): String {
    if (description.isBlank()) return description
    val formatted = formatTimestampToPersianDateTime(newTimestampMillis)
    return if (persianDateTimeInDescriptionRegex.containsMatchIn(description)) {
        persianDateTimeInDescriptionRegex.replaceFirst(description, formatted)
    } else {
        description
    }
}

data class CollectionCycleKey(
    val startYear: Int,
    val startMonth: Int
) : Comparable<CollectionCycleKey> {
    val endYear: Int
        get() = if (startMonth == 12) startYear + 1 else startYear

    val endMonth: Int
        get() = if (startMonth == 12) 1 else startMonth + 1

    fun previous(): CollectionCycleKey =
        if (startMonth == 1) CollectionCycleKey(startYear - 1, 12)
        else CollectionCycleKey(startYear, startMonth - 1)

    fun next(): CollectionCycleKey =
        if (startMonth == 12) CollectionCycleKey(startYear + 1, 1)
        else CollectionCycleKey(startYear, startMonth + 1)

    fun toStorageKey(): String = "$startYear-${startMonth.toString().padStart(2, '0')}"

    fun formatTitle(cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()): String {
        val startOverride = cycleOverrides[this]?.let(::normalizeEpochMillis)?.takeIf { it > 0L }
        val (sYear, sMonth, sDay) = if (startOverride != null) {
            val d = PersianDate(Date(startOverride))
            Triple(d.shYear, d.shMonth, d.shDay)
        } else {
            Triple(startYear, startMonth, CYCLE_START_DAY)
        }

        val nextKey = next()
        val endOverride = cycleOverrides[nextKey]?.let(::normalizeEpochMillis)?.takeIf { it > 0L }
        val (eYear, eMonth, eDay) = if (endOverride != null) {
            val d = PersianDate(Date(endOverride))
            Triple(d.shYear, d.shMonth, d.shDay)
        } else {
            Triple(endYear, endMonth, CYCLE_START_DAY - 1)
        }

        val startMonthName = getPersianMonthName(sMonth)
        val endMonthName = getPersianMonthName(eMonth)
        val startDayStr = sDay.toString().toPersianDigits()
        val endDayStr = eDay.toString().toPersianDigits()
        return if (sYear == eYear) {
            "$startDayStr $startMonthName تا $endDayStr $endMonthName ${eYear.toString().toPersianDigits()}"
        } else {
            "$startDayStr $startMonthName ${sYear.toString().toPersianDigits()} تا $endDayStr $endMonthName ${eYear.toString().toPersianDigits()}"
        }
    }

    override fun compareTo(other: CollectionCycleKey): Int {
        val yearCmp = startYear.compareTo(other.startYear)
        return if (yearCmp != 0) yearCmp else startMonth.compareTo(other.startMonth)
    }
}

fun parseCollectionCycleKeyOrNull(raw: String): CollectionCycleKey? {
    val parts = raw.trim().split("-")
    if (parts.size != 2) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    if (year !in 1300..1600 || month !in 1..12) return null
    return CollectionCycleKey(year, month)
}

fun encodeCycleOverrides(overrides: Map<CollectionCycleKey, Long>): String {
    if (overrides.isEmpty()) return "{}"
    val rawMap = overrides.entries
        .sortedBy { it.key }
        .associate { (key, value) -> key.toStorageKey() to normalizeEpochMillis(value) }
    return cycleOverridesJson.encodeToString(rawMap)
}

fun decodeCycleOverrides(raw: String): Map<CollectionCycleKey, Long> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val parsed = cycleOverridesJson.decodeFromString<Map<String, Long>>(raw)
        parsed.mapNotNull { (keyStr, ts) ->
            val key = parseCollectionCycleKeyOrNull(keyStr) ?: return@mapNotNull null
            val millis = normalizeEpochMillis(ts)
            if (millis <= 0L) null else key to millis
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }
}

fun isCurrentSalaryMonthOpen(
    cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap(),
    currentYear: Int = getCurrentShamsiYear(),
    currentMonth: Int = getCurrentShamsiMonth(),
    currentDay: Int = getCurrentShamsiDay(),
): Boolean {
    return currentDay >= CYCLE_START_DAY ||
        cycleOverrides.containsKey(CollectionCycleKey(currentYear, currentMonth))
}

fun getSalaryTargetYearMonth(
    cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap(),
    currentYear: Int = getCurrentShamsiYear(),
    currentMonth: Int = getCurrentShamsiMonth(),
    currentDay: Int = getCurrentShamsiDay(),
): Pair<Int, Int> {
    val isOpen = isCurrentSalaryMonthOpen(
        cycleOverrides = cycleOverrides,
        currentYear = currentYear,
        currentMonth = currentMonth,
        currentDay = currentDay,
    )
    return if (isOpen) {
        currentYear to currentMonth
    } else if (currentMonth == 1) {
        (currentYear - 1) to 12
    } else {
        currentYear to (currentMonth - 1)
    }
}

fun normalizeEpochMillis(rawTimestamp: Long): Long {
    if (rawTimestamp <= 0L) return 0L
    return if (rawTimestamp < 100_000_000_000L) rawTimestamp * 1000L else rawTimestamp
}

fun getCollectionCycleForTimestamp(
    rawTimestamp: Long,
    cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()
): CollectionCycleKey? {
    val millis = normalizeEpochMillis(rawTimestamp)
    if (millis <= 0L) return null

    val recordDate = PersianDate(Date(millis))
    val rYear = recordDate.shYear
    val rMonth = recordDate.shMonth
    val rDay = recordDate.shDay

    val currentMonthKey = CollectionCycleKey(rYear, rMonth)
    if (rDay >= CYCLE_START_DAY) {
        val nextKey = currentMonthKey.next()
        val nextOverride = cycleOverrides[nextKey]?.let(::normalizeEpochMillis)?.takeIf { it > 0L }
        return if (nextOverride != null && millis >= nextOverride) {
            nextKey
        } else {
            currentMonthKey
        }
    }

    val currentOverride = cycleOverrides[currentMonthKey]?.let(::normalizeEpochMillis)?.takeIf { it > 0L }
    if (currentOverride != null && millis >= currentOverride) {
        return currentMonthKey
    }

    return currentMonthKey.previous()
}

fun getCurrentCollectionCycle(
    referenceMillis: Long = System.currentTimeMillis(),
    cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()
): CollectionCycleKey {
    return getCollectionCycleForTimestamp(referenceMillis, cycleOverrides)
        ?: CollectionCycleKey(getCurrentShamsiYear(), getCurrentShamsiMonth())
}

fun isTimestampInCurrentCycle(
    rawTimestamp: Long,
    referenceMillis: Long = System.currentTimeMillis(),
    cycleOverrides: Map<CollectionCycleKey, Long> = emptyMap()
): Boolean {
    val recordCycle = getCollectionCycleForTimestamp(rawTimestamp, cycleOverrides) ?: return false
    return recordCycle == getCurrentCollectionCycle(referenceMillis, cycleOverrides)
}
