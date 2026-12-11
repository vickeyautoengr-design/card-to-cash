package com.cardtocash.customer.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cardtocash.core.firebase.FirebaseClient
import com.cardtocash.core.firebase.OtpUiState
import com.cardtocash.core.firebase.PhoneOtpManager
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LanguagePreferences
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.ReferredCustomerSummary
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WalletLedgerEntry
import com.cardtocash.core.model.WithdrawalRequest
import com.cardtocash.customer.data.CustomerRepository
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class CustomerAuthRoute {
    data object Loading : CustomerAuthRoute()
    data object Unauthenticated : CustomerAuthRoute()
    data object NeedsRegistration : CustomerAuthRoute()
    data object Authenticated : CustomerAuthRoute()
}

data class CustomerUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val route: CustomerAuthRoute = CustomerAuthRoute.Loading,
    val otpState: OtpUiState = OtpUiState.EnterPhone,
    val deepLinkReferralCode: String = "",
    val profile: CustomerProfile? = null,
    val referredCustomers: List<ReferredCustomerSummary> = emptyList(),
    val myTransactions: List<SwipeTransaction> = emptyList(),
    val referralTransactions: List<SwipeTransaction> = emptyList(),
    val walletLedger: List<WalletLedgerEntry> = emptyList(),
    val withdrawals: List<WithdrawalRequest> = emptyList(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class CustomerViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = CustomerRepository()
    private val otpManager = PhoneOtpManager()
    private var lastResendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val _uiState = MutableStateFlow(
        CustomerUiState(language = LanguagePreferences.load(application))
    )
    val uiState: StateFlow<CustomerUiState> = _uiState.asStateFlow()

    init {
        refreshSession()
    }

    fun setDeepLinkReferralCode(code: String) {
        if (code.isNotBlank()) {
            _uiState.update { it.copy(deepLinkReferralCode = code.trim().uppercase()) }
        }
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == AppLanguage.ENGLISH) AppLanguage.TAMIL else AppLanguage.ENGLISH
        setLanguage(next)
    }

    fun setLanguage(language: AppLanguage) {
        LanguagePreferences.save(getApplication(), language)
        _uiState.update { it.copy(language = language) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun refreshSession() {
        val user = FirebaseClient.auth.currentUser
        if (user == null) {
            _uiState.update {
                it.copy(
                    route = CustomerAuthRoute.Unauthenticated,
                    profile = null,
                    isBusy = false
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val profile = repo.getMyCustomerProfile(user.uid)
                if (profile == null) {
                    _uiState.update {
                        it.copy(route = CustomerAuthRoute.NeedsRegistration, profile = null, isBusy = false)
                    }
                } else {
                    repo.recordLogin()
                    loadAllCustomerData(profile)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        route = CustomerAuthRoute.Unauthenticated,
                        isBusy = false,
                        errorMessage = e.localizedMessage
                    )
                }
            }
        }
    }

    fun refreshDashboard() {
        val user = FirebaseClient.auth.currentUser ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val profile = repo.getMyCustomerProfile(user.uid)
                if (profile != null) {
                    loadAllCustomerData(profile)
                } else {
                    _uiState.update { it.copy(route = CustomerAuthRoute.NeedsRegistration, isBusy = false) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    private suspend fun loadAllCustomerData(profile: CustomerProfile) {
        val uid = profile.uid
        val referrals = runCatching { repo.fetchReferredCustomers() }.getOrDefault(emptyList())
        val myTxs = runCatching { repo.fetchMyTransactions(uid) }.getOrDefault(emptyList())
        val refTxs = runCatching { repo.fetchReferralTransactions(uid) }.getOrDefault(emptyList())
        val ledger = runCatching { repo.fetchWalletLedger(uid) }.getOrDefault(emptyList())
        val withdrawals = runCatching { repo.fetchMyWithdrawals(uid) }.getOrDefault(emptyList())

        _uiState.update {
            it.copy(
                route = CustomerAuthRoute.Authenticated,
                profile = profile,
                referredCustomers = referrals,
                myTransactions = myTxs,
                referralTransactions = refTxs,
                walletLedger = ledger,
                withdrawals = withdrawals,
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
            onAutoVerified = { credential ->
                signInWithCredential(credential)
            },
            onError = { msg ->
                _uiState.update {
                    it.copy(otpState = OtpUiState.EnterPhone, errorMessage = msg)
                }
            }
        )
    }

    fun verifyOtpCode(verificationId: String, code: String) {
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        signInWithCredential(credential)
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
                _uiState.update {
                    it.copy(otpState = OtpUiState.EnterPhone, errorMessage = e.localizedMessage)
                }
            }
        }
    }

    fun registerCustomer(name: String, address: String?, referralCode: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                repo.registerCustomer(name, address, referralCode)
                refreshSession()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun updateProfile(name: String, address: String?, successMsg: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
            try {
                repo.updateProfile(name, address)
                _uiState.update { it.copy(infoMessage = successMsg) }
                refreshDashboard()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun requestWithdrawal(amountPaise: Long, note: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
            try {
                repo.requestWithdrawal(amountPaise, note)
                refreshDashboard()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun cancelWithdrawal(withdrawalId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                repo.cancelWithdrawal(withdrawalId)
                refreshDashboard()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun logout() {
        FirebaseClient.auth.signOut()
        _uiState.update {
            CustomerUiState(
                language = it.language,
                route = CustomerAuthRoute.Unauthenticated,
                otpState = OtpUiState.EnterPhone
            )
        }
    }
}
