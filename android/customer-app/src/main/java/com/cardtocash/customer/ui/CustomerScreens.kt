package com.cardtocash.customer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.ReferredCustomerSummary
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WalletLedgerEntry
import com.cardtocash.core.model.WithdrawalRequest
import com.cardtocash.core.ui.AppColors
import com.cardtocash.core.ui.BrandedTopBar
import com.cardtocash.core.ui.LanguageSelectorCard
import com.cardtocash.core.ui.StatTile
import com.cardtocash.core.ui.StatusBadge
import com.cardtocash.core.util.Formatters

@Composable
fun CustomerRegistrationScreen(
    prefilledReferralCode: String,
    isBusy: Boolean,
    errorMessage: String?,
    onToggleLanguage: () -> Unit,
    onSubmit: (name: String, address: String?, referralCode: String?) -> Unit,
    onLogout: () -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var referralCode by remember(prefilledReferralCode) { mutableStateOf(prefilledReferralCode) }
    var localError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            BrandedTopBar(
                title = strings.appCustomerTitle,
                onToggleLanguage = onToggleLanguage
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = strings.completeRegistration, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; localError = null },
                label = { Text(strings.fullName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(strings.addressOptional) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = referralCode,
                onValueChange = { referralCode = it.uppercase() },
                label = { Text(strings.referralCodeOptional) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val err = localError ?: errorMessage
            if (!err.isNullOrBlank()) {
                Text(text = err, color = AppColors.Red, style = MaterialTheme.typography.bodyMedium)
            }
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    if (name.trim().length < 2) {
                        localError = "${strings.fullName} (min 2 chars)"
                    } else {
                        onSubmit(name, address.ifBlank { null }, referralCode.ifBlank { null })
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.registerButton)
            }
            TextButton(onClick = onLogout, modifier = Modifier.align(Alignment.End)) {
                Text(strings.logout)
            }
        }
    }
}

@Composable
fun CustomerHomeShell(
    state: CustomerUiState,
    onToggleLanguage: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRefresh: () -> Unit,
    onRequestWithdrawal: (amountPaise: Long, note: String?) -> Unit,
    onCancelWithdrawal: (withdrawalId: String) -> Unit,
    onUpdateProfile: (name: String, address: String?, successMsg: String) -> Unit,
    onLogout: () -> Unit,
) {
    val strings = LocalStrings.current
    val profile = state.profile ?: return
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            BrandedTopBar(
                title = profile.name,
                subtitle = "${strings.customerIdLabel}: ${profile.customerId}",
                onToggleLanguage = onToggleLanguage,
                onRefresh = onRefresh
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.AccountBalanceWallet, null) },
                    label = { Text(strings.navHome) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Group, null) },
                    label = { Text(strings.navReferrals) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.History, null) },
                    label = { Text(strings.navActivity) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Payments, null) },
                    label = { Text(strings.navWithdraw) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Person, null) },
                    label = { Text(strings.navProfile) }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (!state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage,
                    color = AppColors.Red,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            if (!state.infoMessage.isNullOrBlank()) {
                Text(
                    text = state.infoMessage,
                    color = AppColors.Emerald,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            when (selectedTab) {
                0 -> CustomerWalletDashboardTab(
                    profile = profile,
                    onGoToWithdraw = { selectedTab = 3 },
                    onGoToReferrals = { selectedTab = 1 }
                )
                1 -> CustomerReferralsTab(
                    profile = profile,
                    referrals = state.referredCustomers
                )
                2 -> CustomerActivityTab(
                    myTransactions = state.myTransactions,
                    referralTransactions = state.referralTransactions,
                    walletLedger = state.walletLedger
                )
                3 -> CustomerWithdrawTab(
                    profile = profile,
                    withdrawals = state.withdrawals,
                    isBusy = state.isBusy,
                    onRequestWithdrawal = onRequestWithdrawal,
                    onCancelWithdrawal = onCancelWithdrawal
                )
                4 -> CustomerProfileTab(
                    profile = profile,
                    currentLanguage = state.language,
                    isBusy = state.isBusy,
                    onSelectLanguage = onSelectLanguage,
                    onSaveProfile = { name, addr -> onUpdateProfile(name, addr, strings.profileUpdated) },
                    onLogout = onLogout
                )
            }
        }
    }
}

@Composable
private fun CustomerWalletDashboardTab(
    profile: CustomerProfile,
    onGoToWithdraw: () -> Unit,
    onGoToReferrals: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.availableWalletBalance,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        StatusBadge(profile.status)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = Formatters.formatInr(profile.walletAvailablePaise),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (profile.walletReservedPaise > 0L) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${strings.reservedBalance}: ${Formatters.formatInr(profile.walletReservedPaise)}",
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onGoToWithdraw,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onPrimary,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(strings.submitWithdrawal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    label = strings.totalCommissionEarned,
                    value = Formatters.formatInr(profile.totalCommissionEarnedPaise),
                    valueColor = AppColors.Emerald,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = strings.totalWithdrawn,
                    value = Formatters.formatInr(profile.totalWithdrawnPaise),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    label = strings.commissionRateLabel,
                    value = Formatters.formatPercent(profile.commissionRatePercent),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = strings.directReferralsTitle,
                    value = profile.referredCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            ReferralShareCard(
                referralCode = profile.referralCode,
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Referral Code", profile.referralCode))
                    Toast.makeText(context, strings.codeCopied, Toast.LENGTH_SHORT).show()
                },
                onShareWhatsApp = { shareReferralMessage(context, profile, whatsappOnly = true) },
                onShareGeneral = { shareReferralMessage(context, profile, whatsappOnly = false) },
                onViewReferrals = onGoToReferrals
            )
        }
    }
}

@Composable
private fun ReferralShareCard(
    referralCode: String,
    onCopy: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareGeneral: () -> Unit,
    onViewReferrals: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = strings.yourReferralCode, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = referralCode,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.copyCode)
                }
            }
            Text(
                text = strings.referralInfoBanner,
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.MutedText
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onShareWhatsApp,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Emerald),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.shareViaWhatsApp)
                }
                OutlinedButton(
                    onClick = onShareGeneral,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.shareReferral)
                }
            }
            if (onViewReferrals != null) {
                TextButton(onClick = onViewReferrals, modifier = Modifier.align(Alignment.End)) {
                    Text(strings.directReferralsTitle)
                }
            }
        }
    }
}

private fun shareReferralMessage(context: Context, profile: CustomerProfile, whatsappOnly: Boolean) {
    val link = "https://cardtocash.app/register?ref=${profile.referralCode}"
    val message =
        "Join Card-to-Cash Rewards using my referral code: ${profile.referralCode}\n" +
            "Register here: $link\n\n" +
            "எனது பரிந்துரை குறியீடு: ${profile.referralCode}\n" +
            "பதிவு செய்ய இணைப்பு: $link"

    if (whatsappOnly) {
        val waIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://wa.me/?text=${Uri.encode(message)}")
        }
        runCatching { context.startActivity(waIntent) }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(fallback, "Share Referral"))
        }
    } else {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(intent, "Share Referral"))
    }
}

@Composable
private fun CustomerReferralsTab(
    profile: CustomerProfile,
    referrals: List<ReferredCustomerSummary>
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ReferralShareCard(
                referralCode = profile.referralCode,
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Referral Code", profile.referralCode))
                    Toast.makeText(context, strings.codeCopied, Toast.LENGTH_SHORT).show()
                },
                onShareWhatsApp = { shareReferralMessage(context, profile, whatsappOnly = true) },
                onShareGeneral = { shareReferralMessage(context, profile, whatsappOnly = false) }
            )
        }
        item {
            Text(
                text = "${strings.directReferralsTitle} (${referrals.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (referrals.isEmpty()) {
            item {
                Text(
                    text = strings.noReferralsYet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.MutedText
                )
            }
        } else {
            items(referrals, key = { it.uid }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = item.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${item.customerId} • ${item.maskedMobile}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.MutedText
                            )
                            Text(
                                text = Formatters.formatDateOnly(item.createdAtMillis),
                                style = MaterialTheme.typography.labelMedium,
                                color = AppColors.MutedText
                            )
                        }
                        StatusBadge(item.status)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerActivityTab(
    myTransactions: List<SwipeTransaction>,
    referralTransactions: List<SwipeTransaction>,
    walletLedger: List<WalletLedgerEntry>
) {
    val strings = LocalStrings.current
    var showCommissions by remember { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = showCommissions,
                onClick = { showCommissions = true },
                label = { Text(strings.commissionHistory) }
            )
            FilterChip(
                selected = !showCommissions,
                onClick = { showCommissions = false },
                label = { Text(strings.swipeTransactions) }
            )
        }

        if (showCommissions) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (walletLedger.isEmpty() && referralTransactions.isEmpty()) {
                    item {
                        Text(strings.noCommissionsYet, color = AppColors.MutedText)
                    }
                } else {
                    items(walletLedger, key = { it.entryId }) { entry ->
                        val isCredit = entry.deltaAvailablePaise > 0L && entry.type == "COMMISSION_CREDIT"
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = entry.type.replace("_", " "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isCredit) AppColors.Emerald else MaterialTheme.colorScheme.primary
                                    )
                                    val displayDelta = when {
                                        entry.deltaAvailablePaise != 0L -> entry.deltaAvailablePaise
                                        else -> entry.deltaReservedPaise
                                    }
                                    val prefix = if (displayDelta >= 0) "+" else ""
                                    Text(
                                        text = "$prefix${Formatters.formatInr(displayDelta)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (displayDelta >= 0) AppColors.Emerald else AppColors.Red
                                    )
                                }
                                Text(text = entry.description, style = MaterialTheme.typography.bodyMedium)
                                if (!entry.payoutReceiptNumber.isNullOrBlank()) {
                                    Text(
                                        text = "${strings.receiptNumberLabel}: ${entry.payoutReceiptNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AppColors.Blue
                                    )
                                }
                                Text(
                                    text = "${strings.availableWalletBalance}: ${Formatters.formatInr(entry.balanceAfterAvailablePaise)} • ${Formatters.formatDateTime(entry.createdAt?.toDate()?.time)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AppColors.MutedText
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (myTransactions.isEmpty()) {
                    item {
                        Text(strings.noTransactionsYet, color = AppColors.MutedText)
                    }
                } else {
                    items(myTransactions, key = { it.transactionId }) { tx ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.referenceNo}: ${tx.referenceNumber}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusBadge(tx.status)
                                }
                                Text(
                                    text = "${strings.amountLabel}: ${Formatters.formatInr(tx.amountPaise)}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = Formatters.formatDateTime(tx.transactionDate?.toDate()?.time),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AppColors.MutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerWithdrawTab(
    profile: CustomerProfile,
    withdrawals: List<WithdrawalRequest>,
    isBusy: Boolean,
    onRequestWithdrawal: (amountPaise: Long, note: String?) -> Unit,
    onCancelWithdrawal: (withdrawalId: String) -> Unit
) {
    val strings = LocalStrings.current
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = strings.requestWithdrawalTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${strings.availableWalletBalance}: ${Formatters.formatInr(profile.walletAvailablePaise)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = AppColors.Emerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.minWithdrawalHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.MutedText
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it; localError = null },
                        label = { Text(strings.withdrawAmountLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (profile.walletAvailablePaise >= 10_000L) {
                                    amountInput = String.format("%.2f", profile.walletAvailablePaise / 100.0)
                                    localError = null
                                }
                            },
                            enabled = profile.walletAvailablePaise >= 10_000L
                        ) {
                            Text(strings.fullBalanceButton)
                        }
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(strings.txNotesOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!localError.isNullOrBlank()) {
                        Text(text = localError!!, color = AppColors.Red, style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(
                        onClick = {
                            val paise = Formatters.rupeesInputToPaise(amountInput)
                            if (paise == null || paise < 10_000L) {
                                localError = strings.minWithdrawalHint
                            } else if (paise > profile.walletAvailablePaise) {
                                localError = "Exceeds available balance"
                            } else {
                                onRequestWithdrawal(paise, noteInput.ifBlank { null })
                                amountInput = ""
                                noteInput = ""
                            }
                        },
                        enabled = !isBusy && profile.walletAvailablePaise >= 10_000L,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.submitWithdrawal)
                    }
                }
            }
        }

        item {
            Text(text = strings.withdrawalHistoryTitle, style = MaterialTheme.typography.titleMedium)
        }

        if (withdrawals.isEmpty()) {
            item { Text(strings.noWithdrawalsYet, color = AppColors.MutedText) }
        } else {
            items(withdrawals, key = { it.withdrawalId }) { w ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Formatters.formatInr(w.requestedAmountPaise),
                                style = MaterialTheme.typography.titleLarge
                            )
                            StatusBadge(w.status)
                        }
                        if (w.status == "PAID") {
                            Text(
                                text = "${strings.paidAmountLabel}: ${Formatters.formatInr(w.paidAmountPaise)}",
                                color = AppColors.Emerald,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (w.releasedAmountPaise > 0L) {
                                Text(
                                    text = "${strings.releasedAmountLabel}: ${Formatters.formatInr(w.releasedAmountPaise)}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (!w.payoutReceiptNumber.isNullOrBlank()) {
                                Text(
                                    text = "${strings.receiptNumberLabel}: ${w.payoutReceiptNumber}",
                                    color = AppColors.Blue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (!w.adminNote.isNullOrBlank()) {
                            Text(
                                text = w.adminNote!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.MutedText
                            )
                        }
                        Text(
                            text = Formatters.formatDateTime(w.createdAt?.toDate()?.time),
                            style = MaterialTheme.typography.labelMedium,
                            color = AppColors.MutedText
                        )
                        if (w.status == "PENDING") {
                            TextButton(
                                onClick = { onCancelWithdrawal(w.withdrawalId) },
                                enabled = !isBusy,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(strings.cancelRequest, color = AppColors.Red)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerProfileTab(
    profile: CustomerProfile,
    currentLanguage: AppLanguage,
    isBusy: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSaveProfile: (name: String, address: String?) -> Unit,
    onLogout: () -> Unit
) {
    val strings = LocalStrings.current
    var nameInput by remember(profile.name) { mutableStateOf(profile.name) }
    var addressInput by remember(profile.address) { mutableStateOf(profile.address ?: "") }
    var showLogoutDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${strings.customerIdLabel}: ${profile.customerId}", fontWeight = FontWeight.Bold)
                Text("${strings.mobileNumberLabel}: ${profile.mobileNumber}")
                Text("${strings.commissionRateLabel}: ${Formatters.formatPercent(profile.commissionRatePercent)}")
                if (!profile.referredByName.isNullOrBlank()) {
                    Text("${strings.referredByLabel}: ${profile.referredByName} (${profile.referredByCustomerId ?: ""})")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(strings.fullName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    label = { Text(strings.addressOptional) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveProfile(nameInput, addressInput.ifBlank { null }) },
                    enabled = !isBusy && nameInput.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.saveProfile)
                }
            }
        }

        LanguageSelectorCard(
            currentLanguage = currentLanguage,
            onSelectLanguage = onSelectLanguage
        )

        OutlinedButton(
            onClick = { showLogoutDialog = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(strings.logout)
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(strings.logout) },
            text = { Text(strings.logoutConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) {
                    Text(strings.logout, color = AppColors.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
