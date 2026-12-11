package com.cardtocash.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.cardtocash.admin.ui.AdminAuthRoute
import com.cardtocash.admin.ui.AdminHomeShell
import com.cardtocash.admin.ui.AdminUnauthorizedScreen
import com.cardtocash.admin.ui.AdminViewModel
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.ui.CardToCashTheme
import com.cardtocash.core.ui.LoadingScreen
import com.cardtocash.core.ui.PhoneOtpLoginScreen

class MainActivity : ComponentActivity() {
    private val viewModel: AdminViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsState()
            CardToCashTheme(language = state.language) {
                val strings = LocalStrings.current
                when (state.route) {
                    AdminAuthRoute.Loading -> LoadingScreen()
                    AdminAuthRoute.Unauthenticated -> {
                        PhoneOtpLoginScreen(
                            title = strings.appAdminTitle,
                            subtitle = strings.adminLoginSubtitle,
                            otpState = state.otpState,
                            errorMessage = state.errorMessage,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSendOtp = { activity, phone -> viewModel.sendOtp(activity, phone) },
                            onVerifyOtp = { verId, code -> viewModel.verifyOtpCode(verId, code) },
                            onResendOtp = { activity, phone -> viewModel.sendOtp(activity, phone, isResend = true) },
                            onResetPhone = { viewModel.resetOtpPhone() }
                        )
                    }
                    AdminAuthRoute.Unauthorized -> {
                        AdminUnauthorizedScreen(
                            isBusy = state.isBusy,
                            errorMessage = state.errorMessage,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onBootstrapMainAdmin = { name -> viewModel.bootstrapMainAdmin(name) },
                            onLogout = { viewModel.logout() }
                        )
                    }
                    AdminAuthRoute.Authenticated -> {
                        AdminHomeShell(
                            state = state,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSelectLanguage = { lang -> viewModel.setLanguage(lang) },
                            onRefresh = { viewModel.refreshAll() },
                            onCreateCustomer = { name, mobile, addr, refCode, rate ->
                                viewModel.createCustomer(name, mobile, addr, refCode, rate)
                            },
                            onUpdateCommissionRate = { uid, rate, reason ->
                                viewModel.updateCommissionRate(uid, rate, reason)
                            },
                            onUpdateReferral = { uid, code, reason ->
                                viewModel.updateCustomerReferral(uid, code, reason)
                            },
                            onCreateTransaction = { uid, refNo, dateMs, amountPaise, notes ->
                                viewModel.createTransaction(uid, refNo, dateMs, amountPaise, notes)
                            },
                            onApproveTransaction = { txId -> viewModel.approveTransaction(txId) },
                            onRejectTransaction = { txId, reason -> viewModel.rejectTransaction(txId, reason) },
                            onReviewWithdrawal = { wId, decision, note ->
                                viewModel.reviewWithdrawal(wId, decision, note)
                            },
                            onConfirmPayout = { wId, paidPaise, note ->
                                viewModel.confirmPayout(wId, paidPaise, note)
                            },
                            onUpsertStaff = { name, mobile, role, active ->
                                viewModel.upsertStaff(name, mobile, role, active)
                            },
                            onLoadReport = { reportType, custId -> viewModel.loadReport(reportType, custId) },
                            onLogout = { viewModel.logout() }
                        )
                    }
                }
            }
        }
    }
}
