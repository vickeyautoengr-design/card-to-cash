package com.cardtocash.customer.data

import com.cardtocash.core.firebase.FirebaseClient
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.ReferredCustomerSummary
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WalletLedgerEntry
import com.cardtocash.core.model.WithdrawalRequest
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

class CustomerRepository {
    private val db = FirebaseClient.db

    suspend fun getMyCustomerProfile(uid: String): CustomerProfile? {
        val snap = db.collection("customers").document(uid).get().await()
        return if (snap.exists()) snap.toObject(CustomerProfile::class.java) else null
    }

    suspend fun recordLogin() {
        runCatching {
            FirebaseClient.callFunction("recordLogin", mapOf("appType" to "CUSTOMER"))
        }
    }

    suspend fun registerCustomer(
        name: String,
        address: String?,
        referralCode: String?
    ) {
        FirebaseClient.callFunction(
            "registerCustomer",
            mapOf(
                "name" to name.trim(),
                "address" to address?.trim()?.ifBlank { null },
                "referralCode" to referralCode?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun updateProfile(name: String, address: String?) {
        FirebaseClient.callFunction(
            "updateMyProfile",
            mapOf(
                "name" to name.trim(),
                "address" to address?.trim()?.ifBlank { null }
            )
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun fetchReferredCustomers(): List<ReferredCustomerSummary> {
        val raw = FirebaseClient.callFunction("getReferredCustomers") as? Map<String, Any?> ?: return emptyList()
        val items = raw["items"] as? List<Map<String, Any?>> ?: return emptyList()
        return items.map { item ->
            ReferredCustomerSummary(
                uid = item["uid"] as? String ?: "",
                customerId = item["customerId"] as? String ?: "",
                name = item["name"] as? String ?: "",
                maskedMobile = item["maskedMobile"] as? String ?: "",
                status = item["status"] as? String ?: "ACTIVE",
                createdAtMillis = (item["createdAtMillis"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    suspend fun fetchMyTransactions(uid: String): List<SwipeTransaction> {
        val snap = db.collection("transactions")
            .whereEqualTo("customerUid", uid)
            .orderBy("transactionDate", Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .await()
        return snap.toObjects(SwipeTransaction::class.java)
    }

    suspend fun fetchReferralTransactions(uid: String): List<SwipeTransaction> {
        val snap = db.collection("transactions")
            .whereEqualTo("referrerUid", uid)
            .orderBy("transactionDate", Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .await()
        return snap.toObjects(SwipeTransaction::class.java)
    }

    suspend fun fetchWalletLedger(uid: String): List<WalletLedgerEntry> {
        val snap = db.collection("walletLedger")
            .whereEqualTo("customerUid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .get()
            .await()
        return snap.toObjects(WalletLedgerEntry::class.java)
    }

    suspend fun fetchMyWithdrawals(uid: String): List<WithdrawalRequest> {
        val snap = db.collection("withdrawals")
            .whereEqualTo("customerUid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .await()
        return snap.toObjects(WithdrawalRequest::class.java)
    }

    suspend fun requestWithdrawal(amountPaise: Long, note: String?) {
        FirebaseClient.callFunction(
            "requestWithdrawal",
            mapOf(
                "amountPaise" to amountPaise,
                "note" to note?.trim()?.ifBlank { null }
            )
        )
    }

    suspend fun cancelWithdrawal(withdrawalId: String) {
        FirebaseClient.callFunction(
            "cancelWithdrawal",
            mapOf("withdrawalId" to withdrawalId)
        )
    }
}
