package com.oqba26.monthlypaymentapp.utils

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

private val persianLocale = Locale("fa", "IR")
private val numberFormatThreadLocal = ThreadLocal.withInitial {
    NumberFormat.getNumberInstance(persianLocale)
}

/**
 * Formats a number into a Persian string with thousands separators.
 * Example: 200000.0 -> "۲۰۰٬۰۰۰"
 */
fun formatNumberAsPersian(number: Number): String {
    val value = when (number) {
        is Double -> number.roundToLong()
        is Float -> number.roundToLong()
        else -> number.toLong()
    }
    return (numberFormatThreadLocal.get() ?: NumberFormat.getNumberInstance(persianLocale)).format(value)
}
