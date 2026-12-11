package com.cardtocash.core.model

import com.google.firebase.Timestamp

data class CustomerProfile(
    val uid: String = "",
    val customerId: String = "",
    val name: String = "",
    val mobileNumber: String = "",
    val address: String? = null,
    val referralCode: String = "",
    val referredByUid: String? = null,
    val referredByCustomerId: String? = null,
    val referredByName: String? = null,
    val referredByCode: String? = null,
    val commissionRatePercent: Double = 0.1,
    val walletAvailablePaise: Long = 0L,
    val walletReservedPaise: Long = 0L,
    val totalCommissionEarnedPaise: Long = 0L,
    val totalWithdrawnPaise: Long = 0L,
    val referredCount: Long = 0L,
    val status: String = "ACTIVE",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
    val lastLoginAt: Timestamp? = null,
)

data class ReferredCustomerSummary(
    val uid: String = "",
    val customerId: String = "",
    val name: String = "",
    val maskedMobile: String = "",
    val status: String = "ACTIVE",
    val createdAtMillis: Long = 0L,
)

data class SwipeTransaction(
    val transactionId: String = "",
    val referenceNumber: String = "",
    val customerUid: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val transactionDate: Timestamp? = null,
    val amountPaise: Long = 0L,
    val referrerUid: String? = null,
    val referrerCustomerId: String? = null,
    val referrerName: String? = null,
    val applicableCommissionRatePercent: Double = 0.0,
    val calculatedCommissionPaise: Long = 0L,
    val status: String = "PENDING",
    val commissionCredited: Boolean = false,
    val notes: String? = null,
    val createdByName: String = "",
    val createdByRole: String = "",
    val reviewedByName: String? = null,
    val rejectionReason: String? = null,
    val createdAt: Timestamp? = null,
)

data class WalletLedgerEntry(
    val entryId: String = "",
    val customerUid: String = "",
    val customerId: String = "",
    val type: String = "",
    val deltaAvailablePaise: Long = 0L,
    val deltaReservedPaise: Long = 0L,
    val balanceAfterAvailablePaise: Long = 0L,
    val balanceAfterReservedPaise: Long = 0L,
    val referenceType: String = "",
    val referenceId: String = "",
    val payoutReceiptNumber: String? = null,
    val description: String = "",
    val createdAt: Timestamp? = null,
)

data class WithdrawalRequest(
    val withdrawalId: String = "",
    val customerUid: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val requestedAmountPaise: Long = 0L,
    val reservedAmountPaise: Long = 0L,
    val paidAmountPaise: Long = 0L,
    val releasedAmountPaise: Long = 0L,
    val status: String = "PENDING",
    val payoutReceiptNumber: String? = null,
    val customerNote: String? = null,
    val adminNote: String? = null,
    val reviewedByName: String? = null,
    val paidByName: String? = null,
    val paidAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
)

data class AdminProfile(
    val uid: String = "",
    val name: String = "",
    val mobileNumber: String = "",
    val role: String = "STAFF_ADMIN",
    val active: Boolean = true,
    val createdAt: Timestamp? = null,
    val lastLoginAt: Timestamp? = null,
) {
    val isMainAdmin: Boolean get() = active && role == "MAIN_ADMIN"
    val isStaffAdmin: Boolean get() = active && role == "STAFF_ADMIN"
}

data class RecentLoginItem(
    val uid: String = "",
    val customerId: String = "",
    val name: String = "",
    val mobileNumber: String = "",
    val lastLoginAtMillis: Long = 0L,
)

data class AdminDashboardSummary(
    val totalRegisteredCustomers: Int = 0,
    val totalActiveCustomers: Int = 0,
    val recentLogins: List<RecentLoginItem> = emptyList(),
    val totalTransactions: Int = 0,
    val pendingTransactions: Int = 0,
    val approvedTransactions: Int = 0,
    val totalCommissionEarnedPaise: Long = 0L,
    val pendingWithdrawalRequests: Int = 0,
    val completedCashPayoutsCount: Int = 0,
    val completedCashPayoutsPaise: Long = 0L,
)

data class GeneratedReport(
    val reportType: String = "",
    val generatedAtMillis: Long = 0L,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val csvContent: String = "",
)
