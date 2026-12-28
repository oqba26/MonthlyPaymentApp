package com.oqba26.monthlypaymentapp.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * مهاجرت‌های اسکیمای دیتابیس.
 *
 * تا نسخه ۱۷، اپ از `fallbackToDestructiveMigration()` استفاده می‌کرد؛ یعنی هر تغییر اسکیما
 * کل داده‌ی کاربر را پاک می‌کرد. از نسخه ۱۸ به بعد مهاجرت اجباری است: اگر اسکیما تغییر کند
 * و مهاجرتش نوشته نشده باشد، اپ در زمان بیلد/تست خطا می‌دهد — نه اینکه بی‌صدا داده را پاک کند.
 *
 * هنگام اضافه کردن نسخه‌ی جدید:
 *  ۱. `version` را در [AppDatabase] یکی زیاد کن.
 *  ۲. یک `MIGRATION_<قبلی>_<جدید>` اینجا بنویس و به `addMigrations` در `DatabaseModule` اضافه کن.
 *  ۳. فایل JSON تولیدشده در پوشه‌ی `app/schemas` را کامیت کن (مبنای تست مهاجرت است).
 */

/**
 * ۱۷ → ۱۸: دو ستون برای retry با backoff به صف سینک اضافه می‌شود.
 *
 * جدول‌های `persons` و `payments` دست‌نخورده‌اند، پس هیچ داده‌ی کاربری در این مهاجرت
 * جابه‌جا یا بازنویسی نمی‌شود.
 */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_queue ADD COLUMN attemptCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sync_queue ADD COLUMN lastAttemptAt INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * ۱۸ → ۱۹: ستون روش پرداخت (`paymentMethod`) با مقدار پیش‌فرض `'pos'` به جدول `payments` اضافه می‌شود.
 * تمامی رکوردهای قبلی بدون تغییر باقی می‌مانند.
 */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE payments ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'pos'")
    }
}

/**
 * ۱۹ → ۲۰: پاک‌سازی پرچم `needsSync` روی رکوردهایی که قبلاً سینک شده‌اند ولی به‌خاطر
 * باگ نسخه‌های قبل پس از حذف از `sync_queue` هنوز `needsSync = 1` مانده بودند.
 * رکوردهای واقعاً در انتظار ارسال که هنوز در `sync_queue` هستند دست‌نخورده می‌مانند.
 */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE persons SET needsSync = 0 WHERE needsSync = 1 AND id NOT IN (SELECT entityId FROM sync_queue WHERE type = 'PERSON')"
        )
        db.execSQL(
            "UPDATE payments SET needsSync = 0 WHERE needsSync = 1 AND id NOT IN (SELECT entityId FROM sync_queue WHERE type = 'PAYMENT')"
        )
    }
}

/**
 * ۲۰ → ۲۱: افزودن فیلدهای اختیاری رسید کارتخوان (مرجع، پیگیری، تاریخ/ساعت، کارت ماسک‌شده،
 * مبلغ ریالی، پایانه، وضعیت تأیید، نام فایل تصویر رسید در سرور و مسیر محلی موقت/کش).
 * تمام رکوردهای قبلی بدون تغییر باقی می‌مانند.
 */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptRrn TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptTrace TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptDateTime TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptCard TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptAmountRial REAL")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptTerminalId TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptVerified INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE payments ADD COLUMN receiptImage TEXT")
        db.execSQL("ALTER TABLE payments ADD COLUMN localReceiptImagePath TEXT")
    }
}

/**
 * ۲۱ → ۲۲: افزودن جدول مستقل `expenses` برای ثبت خرج‌کردهای مسجد و شخصی (کارت مشترک).
 * جدول‌های قبلی دست‌نخورده باقی می‌مانند.
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `expenses` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `amount` REAL NOT NULL,
                `expenseType` TEXT NOT NULL,
                `paymentMethod` TEXT NOT NULL,
                `description` TEXT,
                `shamsiYear` INTEGER NOT NULL,
                `shamsiMonth` INTEGER NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `createdAt` INTEGER,
                `receiptKind` TEXT,
                `receiptRrn` TEXT,
                `receiptTrace` TEXT,
                `receiptDateTime` TEXT,
                `receiptCard` TEXT,
                `receiptAmountRial` REAL,
                `receiptTerminalId` TEXT,
                `receiptBankName` TEXT,
                `receiptCounterparty` TEXT,
                `receiptVerified` INTEGER NOT NULL,
                `receiptImage` TEXT,
                `localReceiptImagePath` TEXT,
                `needsSync` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
    }
}

/** همه‌ی مهاجرت‌های شناخته‌شده — به `Room.databaseBuilder(...).addMigrations(*ALL_MIGRATIONS)` داده می‌شود. */
val ALL_MIGRATIONS = arrayOf(MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22)
