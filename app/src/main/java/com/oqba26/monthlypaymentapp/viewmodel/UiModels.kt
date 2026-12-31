package com.oqba26.monthlypaymentapp.viewmodel

import com.oqba26.monthlypaymentapp.data.model.PaymentCategory
import com.oqba26.monthlypaymentapp.data.model.PaymentMethod
import com.oqba26.monthlypaymentapp.data.model.PaymentRecord
import com.oqba26.monthlypaymentapp.data.model.Person
import com.oqba26.monthlypaymentapp.data.model.ReceiptAttachment
import com.oqba26.monthlypaymentapp.utils.YearMonthPeriod

data class PersonUiModel(
    val id: String,
    val name: String,
    val hasPaidThisMonth: Boolean,
    val displayOrder: Long?,
    val createdAt: Long?,
    val debtCount: Int = 0,
    val totalDebtAmount: Double = 0.0,
    val phoneNumber: String? = null,
    val isAnonymous: Boolean = false,
    val monthlyCommitment: Double = 0.0,
    val unpaidMonthsNames: List<String> = emptyList(),
    val unpaidMonths: List<Int> = emptyList(),
    val unpaidMonthRemainingAmounts: Map<Int, Double> = emptyMap(),
    val unpaidPeriods: List<YearMonthPeriod> = emptyList(),
    val unpaidPeriodRemainingAmounts: Map<Int, Double> = emptyMap(),
    val unpaidPeriodCommitmentAmounts: Map<Int, Double> = emptyMap(),
    val currentMonthPaidAmount: Double = 0.0,
    val currentMonthRemainingAmount: Double = 0.0,
    val needsSync: Boolean = false,
    val lastPaymentTime: Long? = null,
    val lastPaymentAmount: Double? = null,
    val lastPaymentMethod: String? = null,
    val lastPaymentHasVerifiedReceipt: Boolean = false,
    val lastPaymentHasReceiptImage: Boolean = false,
    val category: String = PaymentCategory.SALARY,
    val totalPaymentsCount: Int = 0
)

data class PersonListUiState(
    val unpaidPersons: List<PersonUiModel> = emptyList(),
    val paidPersons: List<PersonUiModel> = emptyList(),
    val nonCommittedPersons: List<PersonUiModel> = emptyList(),
    val archivedPersons: List<PersonUiModel> = emptyList(),
    val allActivePersons: List<PersonUiModel> = emptyList(),
    val activeCategory: String = "salary",
    val payments: List<PaymentRecord> = emptyList(),
    val bulkSmsQueue: List<PersonUiModel> = emptyList(),
    val currentBulkIndex: Int = -1,
    val selectedCardForBulk: String? = null,
    val contactSuggestions: List<ContactSuggestion> = emptyList()
)

data class ContactSuggestion(
    val personId: String,
    val personName: String,
    val matches: List<ContactMatch>
)

data class ContactMatch(
    val nameInContacts: String,
    val phoneNumber: String
)

data class PersonKnownCard(
    val cardKey: String,
    val displayCard: String,
    val usageCount: Int,
    val lastTimestamp: Long
)

data class PersonDetailUiState(
    val person: Person? = null,
    val selectedYear: Int = 0,
    val monthStates: List<MonthUiModel> = emptyList(),
    val knownCards: List<PersonKnownCard> = emptyList(),
    val unverifiedPosPayments: List<PaymentRecord> = emptyList()
)

data class MonthUiModel(
    val month: Int,
    val payment: PaymentRecord?,
    val status: MonthStatus,
    val payments: List<PaymentRecord> = emptyList(),
    val paidAmount: Double = 0.0,
    val commitmentAmount: Double = 0.0,
    val remainingAmount: Double = 0.0,
)

enum class MonthStatus {
    PAID,
    PARTIAL,
    AVAILABLE,
    FUTURE_MONTH,
    PAST_YEAR,
    FUTURE_YEAR,
    NOT_COMMITTED
}

enum class PersonListType {
    UNPAID,
    PAID
}

sealed class PersonScreenEvent {
    data object RefreshData : PersonScreenEvent()
    data class AddPerson(
        val name: String,
        val phoneNumber: String?,
        val isAnonymous: Boolean = false,
        val monthlyCommitment: Double = 0.0,
        val startMonth: Int = 1,
        val startYear: Int = 1405,
        val initialPaymentAmount: Double = 0.0,
        val initialPaymentMethod: String = PaymentMethod.POS.code,
        val isNonCommitted: Boolean = false
    ) : PersonScreenEvent()
    data class UpdatePerson(
        val personId: String,
        val name: String,
        val phoneNumber: String?,
        val monthlyCommitment: Double = 0.0,
        val startMonth: Int = 1,
        val startYear: Int = 1403,
        val isAnonymous: Boolean = false
    ) : PersonScreenEvent()
    data class TogglePersonCommitment(
        val personId: String,
        val makeCommitted: Boolean,
        val updatedName: String? = null,
        val startMonth: Int = 1,
        val startYear: Int = 1405
    ) : PersonScreenEvent()
    data class DeletePerson(val personId: String) : PersonScreenEvent()
    data class ArchivePerson(val personId: String) : PersonScreenEvent()
    data class RestorePerson(val personId: String) : PersonScreenEvent()

    data class MovePersonNew(
        val fromIndex: Int,
        val toIndex: Int,
        val listType: PersonListType
    ) : PersonScreenEvent()

    data class CommitReorder(
        val listType: PersonListType
    ) : PersonScreenEvent()

    data class AddQuickPayment(
        val personId: String,
        val amount: Double,
        val description: String,
        val paymentMethod: String = PaymentMethod.POS.code,
        val receiptAttachment: ReceiptAttachment? = null,
        val paymentTimestamp: Long? = null
    ) : PersonScreenEvent()

    data class SelectPerson(val personId: String) : PersonScreenEvent()
    data class ChangeYear(val offset: Int) : PersonScreenEvent()
    data class AddPaymentForMonth(
        val personId: String,
        val month: Int,
        val year: Int,
        val amount: Double,
        val description: String,
        val paymentMethod: String = PaymentMethod.POS.code,
        val receiptAttachment: ReceiptAttachment? = null,
        val paymentTimestamp: Long? = null
    ) : PersonScreenEvent()

    data class UpdatePayment(
        val payment: PaymentRecord,
        val newAmount: Double,
        val newDescription: String,
        val newPaymentMethod: String = payment.paymentMethod,
        val receiptAttachment: ReceiptAttachment? = null,
        val paymentTimestamp: Long? = null
    ) : PersonScreenEvent()

    data class DeletePayment(val payment: PaymentRecord) : PersonScreenEvent()
    data class AttachReceiptToPayments(
        val payments: List<PaymentRecord>,
        val receiptAttachment: ReceiptAttachment
    ) : PersonScreenEvent()
    data class AddBulkPayments(
        val personId: String,
        val months: List<Int>,
        val year: Int,
        val amount: Double,
        val paymentMethod: String = PaymentMethod.POS.code,
        val surplusAmount: Double = 0.0,
        val monthAmounts: Map<Int, Double> = emptyMap(),
        val periodAmounts: Map<Int, Double> = emptyMap(),
        val receiptAttachment: ReceiptAttachment? = null
    ) : PersonScreenEvent()
    data class ExportYearlyReport(val year: Int) : PersonScreenEvent()

    data class ToggleSelection(val personId: String) : PersonScreenEvent()
    data class MoveSelected(val direction: Int, val listType: PersonListType) : PersonScreenEvent()
    data object ClearSelection : PersonScreenEvent()

    data class SetCategory(val category: String) : PersonScreenEvent()
}

data class DashboardUiModel(
    val paidCount: Int = 0,
    val totalCount: Int = 0,
    val totalIncome: Double = 0.0,
    val nonCommittedMonthIncome: Double = 0.0,
    val totalCycleIncome: Double = 0.0,
    val nonCommittedCycleIncome: Double = 0.0,
    val nonCommittedCount: Int = 0,
    val previousCycleIncome: Double = 0.0,
    val previousCycleTitle: String = "",
    val progress: Float = 0f
)

data class MonthlyFinancialReport(
    val year: Int,
    val month: Int,
    val monthName: String,
    val totalAmount: Double,
    val paymentCount: Int,
    val payerNames: List<String>,
    val committedTotal: Double = totalAmount,
    val nonCommittedTotal: Double = 0.0
)

data class CyclePaymentDetail(
    val paymentId: String,
    val personId: String = "",
    val personName: String,
    val amount: Double,
    val targetMonthName: String,
    val targetYear: Int,
    val targetMonth: Int = 0,
    val paymentMethod: PaymentMethod,
    val timestampMillis: Long,
    val isNonCommitted: Boolean = false
)

data class CyclePersonGroup(
    val personId: String,
    val personName: String,
    val totalAmount: Double,
    val latestTimestampMillis: Long,
    val payments: List<CyclePaymentDetail>,
    val isNonCommitted: Boolean = false
)

data class CycleFinancialReport(
    val startYear: Int,
    val startMonth: Int,
    val title: String,
    val isCurrentCycle: Boolean,
    val totalAmount: Double,
    val paymentCount: Int,
    val posTotal: Double,
    val cardPostBankTotal: Double,
    val cardOtherTotal: Double,
    val cashTotal: Double,
    val details: List<CyclePaymentDetail>,
    val personGroups: List<CyclePersonGroup> = emptyList(),
    val committedTotal: Double = totalAmount,
    val nonCommittedTotal: Double = 0.0
)

data class DebtorDetail(
    val personId: String,
    val personName: String,
    val debtCount: Int,
    val totalDebtAmount: Double,
    val unpaidMonthsNames: List<String> = emptyList()
)

data class FinancialReportData(
    val totalAllTimeIncome: Double = 0.0,
    val totalOverdueDebt: Double = 0.0,
    val totalDebtorsCount: Int = 0,
    val debtors: List<DebtorDetail> = emptyList(),
    val monthlyReports: List<MonthlyFinancialReport> = emptyList(),
    val cycleReports: List<CycleFinancialReport> = emptyList()
)
