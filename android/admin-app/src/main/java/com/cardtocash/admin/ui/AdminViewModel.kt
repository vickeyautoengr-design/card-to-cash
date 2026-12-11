package com.cardtocash.admin.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cardtocash.admin.data.AdminRepository
import com.cardtocash.core.firebase.FirebaseClient
import com.cardtocash.core.firebase.OtpUiState
import com.cardtocash.core.firebase.PhoneOtpManager
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LanguagePreferences
import com.cardtocash.core.model.AdminDashboardSummary
import com.cardtocash.core.model.AdminProfile
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.GeneratedReport
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WithdrawalRequest
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class AdminAuthRoute {
    data object Loading : AdminAuthRoute()
    data object Unauthenticated : AdminAuthRoute()
    data object Unauthorized : AdminAuthRoute()
    data object Authenticated : AdminAuthRoute()
}

data class AdminUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val route: AdminAuthRoute = AdminAuthRoute.Loading,
    val otpState: OtpUiState = OtpUiState.EnterPhone,
    val adminProfile: AdminProfile? = null,
    val dashboard: AdminDashboardSummary = AdminDashboardSummary(),
    val customers: List<CustomerProfile> = emptyList(),
    val transactions: List<SwipeTransaction> = emptyList(),
    val withdrawals: List<WithdrawalRequest> = emptyList(),
    val staffList: List<AdminProfile> = emptyList(),
    val activeReport: GeneratedReport? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = AdminRepository()
    private val otpManager = PhoneOtpManager()
    private var lastResendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val _uiState = MutableStateFlow(
        AdminUiState(language = LanguagePreferences.load(application))
    )
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        refreshSession()
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == AppLanguage.ENGLISH) AppLanguage.TAMIL else AppLanguage.ENGLISH
        setLanguage(next)
    }

    fun setLanguage(language: AppLanguage) {
        LanguagePreferences.save(getApplication(), language)
        _uiState.update { it.copy(language = language) }
    }

    fun refreshSession() {
        val user = FirebaseClient.auth.currentUser
        if (user == null) {
            _uiState.update { it.copy(route = AdminAuthRoute.Unauthenticated, adminProfile = null, isBusy = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val profile = repo.getMyAdminProfile(user.uid)
                if (profile == null || !profile.active) {
                    _uiState.update {
                        it.copy(route = AdminAuthRoute.Unauthorized, adminProfile = null, isBusy = false)
                    }
                } else {
                    repo.recordAdminLogin()
                    loadAdminData(profile)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(route = AdminAuthRoute.Unauthorized, isBusy = false, errorMessage = e.localizedMessage)
                }
            }
        }
    }

    fun refreshAll() {
        val profile = _uiState.value.adminProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
            try {
                loadAdminData(profile)
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    private suspend fun loadAdminData(profile: AdminProfile) {
        val summary = runCatching { repo.fetchDashboardSummary() }.getOrDefault(AdminDashboardSummary())
        val customers = runCatching { repo.fetchAllCustomers() }.getOrDefault(emptyList())
        val transactions = runCatching { repo.fetchAllTransactions() }.getOrDefault(emptyList())
        val withdrawals = runCatching { repo.fetchAllWithdrawals() }.getOrDefault(emptyList())
        val staff = if (profile.isMainAdmin) {
            runCatching { repo.fetchAllAdmins() }.getOrDefault(emptyList())
        } else emptyList()

        _uiState.update {
            it.copy(
                route = AdminAuthRoute.Authenticated,
                adminProfile = profile,
                dashboard = summary,
                customers = customers,
                transactions = transactions,
                withdrawals = withdrawals,
                staffList = staff,
                isBusy = false
            )
        }
    }

    fun sendOtp(activity: Activity, phoneE164: String, isResend: Boolean = false) {
        _uiState.update { it.copy(otpState = OtpUiState.SendingOtp, errorMessage = null) }
        otpManager.sendOtp(
            activity = activity,
            phoneE164 = phoneE164,
            resendToken = if (isResend) lastResendToken else null,
            onCodeSent = { verId, token ->
                lastResendToken = token
                _uiState.update {
                    it.copy(otpState = OtpUiState.EnterCode(phoneE164, verId, token))
                }
            },
            onAutoVerified = { credential -> signInWithCredential(credential) },
            onError = { msg ->
                _uiState.update { it.copy(otpState = OtpUiState.EnterPhone, errorMessage = msg) }
            }
        )
    }

    fun verifyOtpCode(verificationId: String, code: String) {
        signInWithCredential(PhoneAuthProvider.getCredential(verificationId, code))
    }

    fun resetOtpPhone() {
        _uiState.update { it.copy(otpState = OtpUiState.EnterPhone, errorMessage = null) }
    }

    private fun signInWithCredential(credential: PhoneAuthCredential) {
        viewModelScope.launch {
            _uiState.update { it.copy(otpState = OtpUiState.VerifyingOtp, errorMessage = null) }
            try {
                FirebaseClient.auth.signInWithCredential(credential).await()
                _uiState.update { it.copy(otpState = OtpUiState.EnterPhone) }
                refreshSession()
            } catch (e: Exception) {
                _uiState.update { it.copy(otpState = OtpUiState.EnterPhone, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun bootstrapMainAdmin(name: String) = runAction {
        repo.bootstrapMainAdmin(name)
        refreshSession()
    }

    fun createCustomer(
        name: String,
        mobile: String,
        address: String?,
        referralCode: String?,
        ratePercent: Double?
    ) = runAction("Customer registered.") {
        repo.createCustomer(name, mobile, address, referralCode, ratePercent)
        refreshAll()
    }

    fun updateCommissionRate(customerUid: String, newRate: Double, reason: String?) =
        runAction("Commission rate updated.") {
            repo.updateCommissionRate(customerUid, newRate, reason)
            refreshAll()
        }

    fun updateCustomerReferral(customerUid: String, newCode: String, reason: String?) =
        runAction("Referral updated.") {
            repo.updateCustomerReferral(customerUid, newCode, reason)
            refreshAll()
        }

    fun createTransaction(
        customerUid: String,
        referenceNumber: String,
        dateMillis: Long,
        amountPaise: Long,
        notes: String?
    ) = runAction("Transaction submitted for approval.") {
        repo.createSwipeTransaction(customerUid, referenceNumber, dateMillis, amountPaise, notes)
        refreshAll()
    }

    fun approveTransaction(transactionId: String) = runAction("Transaction approved & commission credited.") {
        repo.approveTransaction(transactionId)
        refreshAll()
    }

    fun rejectTransaction(transactionId: String, reason: String?) = runAction("Transaction rejected.") {
        repo.rejectTransaction(transactionId, reason)
        refreshAll()
    }

    fun reviewWithdrawal(withdrawalId: String, decision: String, note: String?) =
        runAction("Withdrawal $decision completed.") {
            repo.reviewWithdrawal(withdrawalId, decision, note)
            refreshAll()
        }

    fun confirmPayout(withdrawalId: String, paidPaise: Long, note: String?) =
        runAction("Cash payout confirmed & receipt generated.") {
            repo.confirmPayout(withdrawalId, paidPaise, note)
            refreshAll()
        }

    fun upsertStaff(name: String, mobile: String, role: String, active: Boolean) =
        runAction("Staff account saved.") {
            repo.upsertStaff(name, mobile, role, active)
            refreshAll()
        }

    fun loadReport(reportType: String, customerId: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val report = repo.generateReport(reportType, customerId)
                _uiState.update { it.copy(activeReport = report, isBusy = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    private fun runAction(successMessage: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
            try {
                block()
                if (successMessage != null) {
                    _uiState.update { it.copy(infoMessage = successMessage) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun logout() {
        FirebaseClient.auth.signOut()
        _uiState.update {
            AdminUiState(
                language = it.language,
                route = AdminAuthRoute.Unauthenticated,
                otpState = OtpUiState.EnterPhone
            )
        }
    }
}
