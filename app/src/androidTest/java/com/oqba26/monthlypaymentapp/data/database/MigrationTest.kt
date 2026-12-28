package com.oqba26.monthlypaymentapp.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private companion object {
        const val TEST_DB = "migration-test"
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate18To19_addsPaymentMethodDefaultPos() {
        helper.createDatabase(TEST_DB, 18).apply {
            execSQL(
                "INSERT INTO persons (id, name, isArchived, displayOrder, createdAt, phoneNumber, category, isAnonymous, monthlyCommitment, startMonth, startYear, needsSync) " +
                    "VALUES ('p1', 'علی', 0, 1, 1000, '', 'salary', 0, 300000.0, 1, 1405, 0)"
            )
            execSQL(
                "INSERT INTO payments (id, personId, amount, shamsiYear, shamsiMonth, timestamp, description, createdAt, category, needsSync) " +
                    "VALUES ('pay1', 'p1', 300000.0, 1405, 1, 1000, 'test', 1000, 'salary', 0)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 19, true, MIGRATION_18_19)
        db.query("SELECT id, paymentMethod, amount FROM payments WHERE id = 'pay1'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("pos", cursor.getString(1))
            assertEquals(300000.0, cursor.getDouble(2), 0.01)
        }
        db.close()
    }

    @Test
    fun migrate19To20_clearsStaleNeedsSyncButPreservesQueued() {
        helper.createDatabase(TEST_DB, 19).apply {
            execSQL(
                "INSERT INTO persons (id, name, isArchived, displayOrder, createdAt, phoneNumber, category, isAnonymous, monthlyCommitment, startMonth, startYear, needsSync) " +
                    "VALUES ('p_stale', 'قدیمی', 0, 1, 1000, '', 'salary', 0, 300000.0, 1, 1405, 1)"
            )
            execSQL(
                "INSERT INTO persons (id, name, isArchived, displayOrder, createdAt, phoneNumber, category, isAnonymous, monthlyCommitment, startMonth, startYear, needsSync) " +
                    "VALUES ('p_queued', 'درصف', 0, 2, 1000, '', 'salary', 0, 300000.0, 1, 1405, 1)"
            )
            execSQL(
                "INSERT INTO payments (id, personId, amount, shamsiYear, shamsiMonth, timestamp, description, createdAt, category, paymentMethod, needsSync) " +
                    "VALUES ('pay_stale', 'p_stale', 300000.0, 1405, 1, 1000, '', 1000, 'salary', 'pos', 1)"
            )
            execSQL(
                "INSERT INTO payments (id, personId, amount, shamsiYear, shamsiMonth, timestamp, description, createdAt, category, paymentMethod, needsSync) " +
                    "VALUES ('pay_queued', 'p_queued', 300000.0, 1405, 1, 1000, '', 1000, 'salary', 'pos', 1)"
            )
            execSQL(
                "INSERT INTO sync_queue (entityId, type, operation, attemptCount, lastAttemptAt) " +
                    "VALUES ('p_queued', 'PERSON', 'INSERT', 0, 0)"
            )
            execSQL(
                "INSERT INTO sync_queue (entityId, type, operation, attemptCount, lastAttemptAt) " +
                    "VALUES ('pay_queued', 'PAYMENT', 'INSERT', 0, 0)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 20, true, MIGRATION_19_20)
        db.query("SELECT id, needsSync FROM persons ORDER BY id").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("p_queued", c.getString(0))
            assertEquals(1, c.getInt(1))
            assertEquals(true, c.moveToNext())
            assertEquals("p_stale", c.getString(0))
            assertEquals(0, c.getInt(1))
        }
        db.query("SELECT id, needsSync FROM payments ORDER BY id").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("pay_queued", c.getString(0))
            assertEquals(1, c.getInt(1))
            assertEquals(true, c.moveToNext())
            assertEquals("pay_stale", c.getString(0))
            assertEquals(0, c.getInt(1))
        }
        db.close()
    }

    @Test
    fun migrate20To21_addsReceiptColumnsAndPreservesRows() {
        helper.createDatabase(TEST_DB, 20).apply {
            execSQL(
                "INSERT INTO payments (id, personId, amount, shamsiYear, shamsiMonth, timestamp, description, createdAt, category, paymentMethod, needsSync) " +
                    "VALUES ('pay20', 'p1', 450000.0, 1405, 5, 2000, 'old', 2000, 'salary', 'pos', 0)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 21, true, MIGRATION_20_21)
        db.query("SELECT id, amount, receiptVerified, receiptRrn, receiptCard, receiptImage FROM payments WHERE id = 'pay20'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(450000.0, c.getDouble(1), 0.01)
            assertEquals(0, c.getInt(2))
            assertEquals(true, c.isNull(3))
            assertEquals(true, c.isNull(4))
            assertEquals(true, c.isNull(5))
        }
        db.close()
    }

    @Test
    fun migrateAll18To21_preservesDataAcrossFullChain() {
        helper.createDatabase(TEST_DB, 18).apply {
            execSQL(
                "INSERT INTO persons (id, name, isArchived, displayOrder, createdAt, phoneNumber, category, isAnonymous, monthlyCommitment, startMonth, startYear, needsSync) " +
                    "VALUES ('p_chain', 'رضا', 0, 1, 1000, '09120000000', 'salary', 0, 300000.0, 1, 1405, 1)"
            )
            execSQL(
                "INSERT INTO payments (id, personId, amount, shamsiYear, shamsiMonth, timestamp, description, createdAt, category, needsSync) " +
                    "VALUES ('pay_chain', 'p_chain', 300000.0, 1405, 2, 3000, 'chain', 3000, 'salary', 1)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            21,
            true,
            MIGRATION_18_19,
            MIGRATION_19_20,
            MIGRATION_20_21,
        )
        db.query("SELECT name, needsSync FROM persons WHERE id = 'p_chain'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals("رضا", c.getString(0))
            assertEquals(0, c.getInt(1))
        }
        db.query("SELECT amount, paymentMethod, receiptVerified, needsSync FROM payments WHERE id = 'pay_chain'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(300000.0, c.getDouble(0), 0.01)
            assertEquals("pos", c.getString(1))
            assertEquals(0, c.getInt(2))
            assertEquals(0, c.getInt(3))
        }
        db.close()
    }
}
