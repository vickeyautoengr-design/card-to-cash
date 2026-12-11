package com.cardtocash.admin.data

import com.cardtocash.core.firebase.FirebaseClient
import com.cardtocash.core.model.AdminDashboardSummary
import com.cardtocash.core.model.AdminProfile
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.GeneratedReport
import com.cardtocash.core.model.RecentLoginItem
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WithdrawalRequest
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

class AdminRepository {
    private val db = FirebaseClient.db

    suspend fun getMyAdminProfile(uid: String): AdminProfile? {
        val snap = db.collection("admins").document(uid).get().await()
        return if (snap.exists()) snap.toObject(AdminProfile::class.java) else null
    }

    suspend fun bootstrapMainAdmin(name: String) {
        FirebaseClient.callFunction("bootstrapMainAdmin", mapOf("name" to name.trim()))
    }

    suspend fun recordAdminLogin() {
        runCatching {
            FirebaseClient.callFunction("recordLogin", mapOf("appType" to "ADMIN"))
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun fetchDashboardSummary(): AdminDashboardSummary {
        val raw = FirebaseClient.callFunction("adminGetDashboardSummary") as? Map<String, Any?>
            ?: return AdminDashboardSummary()
        val rawLogins = raw["recentLogins"] as? List<Map<String, Any?>> ?: emptyList()
        return AdminDashboardSummary(
            totalRegisteredCustomers = (raw["totalRegisteredCustomers"] as? Number)?.toInt() ?: 0,
            totalActiveCustomers = (raw["totalActiveCustomers"] as? Number)?.toInt() ?: 0,
            recentLogins = rawLogins.map { item ->
                RecentLoginItem(
                    uid = item["uid"] as? String ?: "",
                    customerId = item["customerId"] as? String ?: "",
                    name = item["name"] as? String ?: "",
                    mobileNumber = item["mobileNumber"] as? String ?: "",
                    lastLoginAtMillis = (item["lastLoginAtMillis"] as? Number)?.toLong() ?: 0L
                )
            },
            totalTransactions = (raw["totalTransactions"] as? Number)?.toInt() ?: 0,
            pendingTransactions = (raw["pendingTransactions"] as? Number)?.toInt() ?: 0,
            approvedTransactions = (raw["approvedTransactions"] as? Number)?.toInt() ?: 0,
            totalCommissionEarnedPaise = (raw["totalCommissionEarnedPaise"] as? Number)?.toLong() ?: 0L,
            pendingWithdrawalRequests = (raw["pendingWithdrawalRequests"] as? Number)?.toInt() ?: 0,
            completedCashPayoutsCount = (raw["completedCashPayoutsCount"] as? Number)?.toInt() ?: 0,
            completedCashPayoutsPaise = (raw["completedCashPayoutsPaise"] as? Number)?.toLong() ?: 0L
        )
    }

    suspend fun fetchAllCustomers(): List<CustomerProfile> {
        val snap = db.collection("customers")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(300)
            .get()
            .await()
        return snap.toObjects(CustomerProfile::class.java)
    }

    suspend fun fetchAllTransactions(): List<SwipeTransaction> {
        val snap = db.collection("transactions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(300)
            .get()
            .await()
        return snap.toObjects(SwipeTransaction::class.java)
    }

    suspend fun fetchAllWithdrawals(): List<WithdrawalRequest> {
        val snap = db.collection("withdrawals")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(300)
            .get()
            .await()
        return snap.toObjects(WithdrawalRequest::class.java)
    }

    suspend fun fetchAllAdmins(): List<AdminProfile> {
        val snap = db.collection("admins")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get()
            .await()
        return snap.toObjects(AdminProfile::class.java)
    }

    suspend fun createCustomer(
        name: String,
        mobileNumber: String,
        address: String?,
        referralCode: String?,
        commissionRatePercent: Double?
    ) {
        val payload = mutableMapOf<String, Any?>(
            "name" to name.trim(),
            "mobileNumber" to mobileNumber.trim(),
            "address" to address?.trim()?.ifBlank { null },
            "referralCode" to referralCode?.trim()?.ifBlank { null }
        )
        if (commissionRatePercent != null) {
            payload["commissionRatePercent"] = commissionRatePercent
        }
        FirebaseClient.callFunction("adminCreateCustomer", payload)
    }

    suspend fun updateCommissionRate(customerUid: String, newRatePercent: Double, reason: String?) {
        FirebaseClient.callFunction(
            "adminUpdateCommissionRate",
            mapOf(
                "customerUid" to customerUid,
                "newRatePercent" to newRatePercent,
                "reason" to reason?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun updateCustomerReferral(customerUid: String, newReferralCode: String, reason: String?) {
        FirebaseClient.callFunction(
            "adminUpdateCustomerReferral",
            mapOf(
                "customerUid" to customerUid,
                "newReferralCode" to newReferralCode.trim(),
                "reason" to reason?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun createSwipeTransaction(
        customerUid: String,
        referenceNumber: String,
        transactionDateMillis: Long,
        amountPaise: Long,
        notes: String?
    ) {
        FirebaseClient.callFunction(
            "adminCreateTransaction",
            mapOf(
                "customerUid" to customerUid,
                "referenceNumber" to referenceNumber.trim(),
                "transactionDateMillis" to transactionDateMillis,
                "amountPaise" to amountPaise,
                "notes" to notes?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun approveTransaction(transactionId: String) {
        FirebaseClient.callFunction(
            "adminApproveTransaction",
            mapOf("transactionId" to transactionId)
        )
    }

    suspend fun rejectTransaction(transactionId: String, reason: String?) {
        FirebaseClient.callFunction(
            "adminRejectTransaction",
            mapOf(
                "transactionId" to transactionId,
                "reason" to reason?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun reviewWithdrawal(withdrawalId: String, decision: String, adminNote: String?) {
        FirebaseClient.callFunction(
            "adminReviewWithdrawal",
            mapOf(
                "withdrawalId" to withdrawalId,
                "decision" to decision,
                "adminNote" to adminNote?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun confirmPayout(withdrawalId: String, actualPaidAmountPaise: Long, adminNote: String?) {
        FirebaseClient.callFunction(
            "adminConfirmPayout",
            mapOf(
                "withdrawalId" to withdrawalId,
                "actualPaidAmountPaise" to actualPaidAmountPaise,
                "adminNote" to adminNote?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun upsertStaff(name: String, mobileNumber: String, role: String, active: Boolean) {
        FirebaseClient.callFunction(
            "adminUpsertStaff",
            mapOf(
                "name" to name.trim(),
                "mobileNumber" to mobileNumber.trim(),
                "role" to role,
                "active" to active
            )
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun generateReport(reportType: String, customerId: String? = null): GeneratedReport {
        val raw = FirebaseClient.callFunction(
            "adminGenerateReport",
            mapOf(
                "reportType" to reportType,
                "customerId" to customerId?.trim()?.ifBlank { null }
            )
        ) as? Map<String, Any?> ?: return GeneratedReport()

        val columns = (raw["columns"] as? List<*>)?.map { it.toString() } ?: emptyList()
        val rows = (raw["rows"] as? List<*>)?.map { row ->
            (row as? List<*>)?.map { cell -> cell?.toString() ?: "" } ?: emptyList()
        } ?: emptyList()

        return GeneratedReport(
            reportType = raw["reportType"] as? String ?: reportType,
            generatedAtMillis = (raw["generatedAtMillis"] as? Number)?.toLong() ?: 0L,
            columns = columns,
            rows = rows,
            csvContent = raw["csvContent"] as? String ?: ""
        )
    }
}
