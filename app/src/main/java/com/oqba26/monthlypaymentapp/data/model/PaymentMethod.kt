package com.oqba26.monthlypaymentapp.data.model

enum class PaymentMethod(
    val code: String,
    val persianTitle: String,
    val shortTitle: String
) {
    POS("pos", "کارتخوان", "کارتخوان"),
    CARD_POSTBANK("card_postbank", "کارت‌به‌کارت پست‌بانک", "کارت پست‌بانک"),
    CARD_OTHER("card_other", "کارت‌به‌کارت سایر", "کارت سایر"),
    CASH("cash", "نقدی", "نقدی");

    companion object {
        fun fromCode(code: String?): PaymentMethod =
            entries.firstOrNull { it.code == code } ?: POS
    }
}
