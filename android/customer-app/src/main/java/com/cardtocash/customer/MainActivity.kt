package com.cardtocash.customer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.ui.CardToCashTheme
import com.cardtocash.core.ui.LoadingScreen
import com.cardtocash.core.ui.PhoneOtpLoginScreen
import com.cardtocash.customer.ui.CustomerAuthRoute
import com.cardtocash.customer.ui.CustomerHomeShell
import com.cardtocash.customer.ui.CustomerRegistrationScreen
import com.cardtocash.customer.ui.CustomerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: CustomerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractReferralFromIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            CardToCashTheme(language = state.language) {
                val strings = LocalStrings.current
                when (state.route) {
                    CustomerAuthRoute.Loading -> LoadingScreen()
                    CustomerAuthRoute.Unauthenticated -> {
                        PhoneOtpLoginScreen(
                            title = strings.appCustomerTitle,
                            subtitle = strings.loginSubtitle,
                            otpState = state.otpState,
                            errorMessage = state.errorMessage,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSendOtp = { activity, phone -> viewModel.sendOtp(activity, phone) },
                            onVerifyOtp = { verId, code -> viewModel.verifyOtpCode(verId, code) },
                            onResendOtp = { activity, phone -> viewModel.sendOtp(activity, phone, isResend = true) },
                            onResetPhone = { viewModel.resetOtpPhone() }
                        )
                    }
                    CustomerAuthRoute.NeedsRegistration -> {
                        CustomerRegistrationScreen(
                            prefilledReferralCode = state.deepLinkReferralCode,
                            isBusy = state.isBusy,
                            errorMessage = state.errorMessage,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSubmit = { name, addr, code -> viewModel.registerCustomer(name, addr, code) },
                            onLogout = { viewModel.logout() }
                        )
                    }
                    CustomerAuthRoute.Authenticated -> {
                        CustomerHomeShell(
                            state = state,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSelectLanguage = { lang -> viewModel.setLanguage(lang) },
                            onRefresh = { viewModel.refreshDashboard() },
                            onRequestWithdrawal = { paise, note -> viewModel.requestWithdrawal(paise, note) },
                            onCancelWithdrawal = { wId -> viewModel.cancelWithdrawal(wId) },
                            onUpdateProfile = { name, addr, msg -> viewModel.updateProfile(name, addr, msg) },
                            onLogout = { viewModel.logout() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractReferralFromIntent(intent)
    }

    private fun extractReferralFromIntent(intent: Intent?) {
        val ref = intent?.data?.getQueryParameter("ref")
        if (!ref.isNullOrBlank()) {
            viewModel.setDeepLinkReferralCode(ref)
        }
    }
}
