package com.cardtocash.admin.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.core.content.FileProvider
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.model.AdminProfile
import com.cardtocash.core.model.CustomerProfile
import com.cardtocash.core.model.GeneratedReport
import com.cardtocash.core.model.SwipeTransaction
import com.cardtocash.core.model.WithdrawalRequest
import com.cardtocash.core.ui.AppColors
import com.cardtocash.core.ui.BrandedTopBar
import com.cardtocash.core.ui.LanguageSelectorCard
import com.cardtocash.core.ui.StatTile
import com.cardtocash.core.ui.StatusBadge
import com.cardtocash.core.util.Formatters
import java.io.File

@Composable
fun AdminUnauthorizedScreen(
    isBusy: Boolean,
    errorMessage: String?,
    onToggleLanguage: () -> Unit,
    onBootstrapMainAdmin: (name: String) -> Unit,
    onLogout: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            BrandedTopBar(
                title = strings.appAdminTitle,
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = AppColors.RedBg)) {
                Text(
                    text = strings.adminNotAuthorized,
                    color = AppColors.Red,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = strings.bootstrapTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = strings.bootstrapHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.MutedText
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.fullName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onBootstrapMainAdmin(name) },
                        enabled = !isBusy && name.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.initializeMainAdmin)
                    }
                }
            }
            if (!errorMessage.isNullOrBlank()) {
                Text(text = errorMessage, color = AppColors.Red)
            }
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Text(strings.logout)
            }
        }
    }
}

@Composable
fun AdminHomeShell(
    state: AdminUiState,
    onToggleLanguage: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRefresh: () -> Unit,
    onCreateCustomer: (name: String, mobile: String, address: String?, refCode: String?, rate: Double?) -> Unit,
    onUpdateCommissionRate: (uid: String, rate: Double, reason: String?) -> Unit,
    onUpdateReferral: (uid: String, refCode: String, reason: String?) -> Unit,
    onCreateTransaction: (custUid: String, refNo: String, dateMillis: Long, amountPaise: Long, notes: String?) -> Unit,
    onApproveTransaction: (txId: String) -> Unit,
    onRejectTransaction: (txId: String, reason: String?) -> Unit,
    onReviewWithdrawal: (wId: String, decision: String, note: String?) -> Unit,
    onConfirmPayout: (wId: String, paidPaise: Long, note: String?) -> Unit,
    onUpsertStaff: (name: String, mobile: String, role: String, active: Boolean) -> Unit,
    onLoadReport: (reportType: String, customerId: String?) -> Unit,
    onLogout: () -> Unit
) {
    val strings = LocalStrings.current
    val admin = state.adminProfile ?: return
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var showAddTxDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BrandedTopBar(
                title = admin.name,
                subtitle = if (admin.isMainAdmin) strings.mainAdminBadge else strings.staffAdminBadge,
                onToggleLanguage = onToggleLanguage,
                onRefresh = onRefresh
            )
        },
        floatingActionButton = {
            when (selectedTab) {
                1 -> FloatingActionButton(onClick = { showAddCustomerDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = strings.addCustomer)
                }
                2 -> FloatingActionButton(onClick = { showAddTxDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = strings.addTransaction)
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, null) },
                    label = { Text(strings.navDashboard) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Group, null) },
                    label = { Text(strings.navCustomers) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null) },
                    label = { Text(strings.navTransactions) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Payments, null) },
                    label = { Text(strings.navPayouts) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Assessment, null) },
                    label = { Text(strings.navReports) }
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            if (!state.infoMessage.isNullOrBlank()) {
                Text(
                    text = state.infoMessage,
                    color = AppColors.Emerald,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            when (selectedTab) {
                0 -> AdminDashboardTab(state)
                1 -> AdminCustomersTab(
                    admin = admin,
                    customers = state.customers,
                    transactions = state.transactions,
                    withdrawals = state.withdrawals,
                    onUpdateRate = onUpdateCommissionRate,
                    onUpdateReferral = onUpdateReferral
                )
                2 -> AdminTransactionsTab(
                    admin = admin,
                    transactions = state.transactions,
                    isBusy = state.isBusy,
                    onApprove = onApproveTransaction,
                    onReject = onRejectTransaction
                )
                3 -> AdminWithdrawalsTab(
                    admin = admin,
                    withdrawals = state.withdrawals,
                    isBusy = state.isBusy,
                    onReview = onReviewWithdrawal,
                    onConfirmPayout = onConfirmPayout
                )
                4 -> AdminReportsAndStaffTab(
                    admin = admin,
                    currentLanguage = state.language,
                    staffList = state.staffList,
                    report = state.activeReport,
                    isBusy = state.isBusy,
                    onSelectLanguage = onSelectLanguage,
                    onLoadReport = onLoadReport,
                    onUpsertStaff = onUpsertStaff,
                    onLogout = onLogout
                )
            }
        }
    }

    if (showAddCustomerDialog) {
        AddCustomerDialog(
            isMainAdmin = admin.isMainAdmin,
            onDismiss = { showAddCustomerDialog = false },
            onSave = { name, mobile, addr, refCode, rate ->
                showAddCustomerDialog = false
                onCreateCustomer(name, mobile, addr, refCode, rate)
            }
        )
    }

    if (showAddTxDialog) {
        AddTransactionDialog(
            customers = state.customers,
            onDismiss = { showAddTxDialog = false },
            onSubmit = { custUid, refNo, dateMillis, amountPaise, notes ->
                showAddTxDialog = false
                onCreateTransaction(custUid, refNo, dateMillis, amountPaise, notes)
            }
        )
    }
}

@Composable
private fun AdminDashboardTab(state: AdminUiState) {
    val strings = LocalStrings.current
    val d = state.dashboard
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(strings.totalCustomers, d.totalRegisteredCustomers.toString(), Modifier.weight(1f))
                StatTile(strings.activeCustomers, d.totalActiveCustomers.toString(), Modifier.weight(1f), AppColors.Emerald)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(strings.totalTransactions, d.totalTransactions.toString(), Modifier.weight(1f))
                StatTile(strings.pendingTransactions, d.pendingTransactions.toString(), Modifier.weight(1f), AppColors.Amber)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(strings.approvedTransactions, d.approvedTransactions.toString(), Modifier.weight(1f), AppColors.Emerald)
                StatTile(strings.totalCommissionEarned, Formatters.formatInr(d.totalCommissionEarnedPaise), Modifier.weight(1f), AppColors.Emerald)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(strings.pendingWithdrawals, d.pendingWithdrawalRequests.toString(), Modifier.weight(1f), AppColors.Amber)
                StatTile(
                    strings.completedPayouts,
                    "${d.completedCashPayoutsCount} (${Formatters.formatInr(d.completedCashPayoutsPaise)})",
                    Modifier.weight(1f),
                    AppColors.Blue
                )
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text(text = strings.recentLogins, style = MaterialTheme.typography.titleMedium)
        }
        if (d.recentLogins.isEmpty()) {
            item { Text(strings.noData, color = AppColors.MutedText) }
        } else {
            items(d.recentLogins, key = { it.uid }) { login ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("${login.name} (${login.customerId})", fontWeight = FontWeight.SemiBold)
                            Text(login.mobileNumber, style = MaterialTheme.typography.bodyMedium, color = AppColors.MutedText)
                        }
                        Text(
                            text = Formatters.formatDateTime(login.lastLoginAtMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = AppColors.MutedText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCustomersTab(
    admin: AdminProfile,
    customers: List<CustomerProfile>,
    transactions: List<SwipeTransaction>,
    withdrawals: List<WithdrawalRequest>,
    onUpdateRate: (uid: String, rate: Double, reason: String?) -> Unit,
    onUpdateReferral: (uid: String, refCode: String, reason: String?) -> Unit,
) {
    val strings = LocalStrings.current
    var search by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerProfile?>(null) }

    val filtered = remember(customers, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) customers
        else customers.filter {
            it.name.lowercase().contains(q) ||
                it.mobileNumber.lowercase().contains(q) ||
                it.customerId.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text(strings.searchCustomerHint) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item { Text(strings.noData, color = AppColors.MutedText) }
            } else {
                items(filtered, key = { it.uid }) { cust ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCustomer = cust },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${cust.name} (${cust.customerId})", style = MaterialTheme.typography.titleMedium)
                                StatusBadge(cust.status)
                            }
                            Text("${cust.mobileNumber} • ${strings.rateLabel}: ${Formatters.formatPercent(cust.commissionRatePercent)}")
                            Text(
                                "${strings.availableWalletBalance}: ${Formatters.formatInr(cust.walletAvailablePaise)} | ${strings.totalCommissionEarned}: ${Formatters.formatInr(cust.totalCommissionEarnedPaise)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.Emerald
                            )
                        }
                    }
                }
            }
        }
    }

    selectedCustomer?.let { cust ->
        CustomerDetailDialog(
            customer = cust,
            isMainAdmin = admin.isMainAdmin,
            customerTransactions = transactions.filter { it.customerUid == cust.uid || it.referrerUid == cust.uid },
            customerWithdrawals = withdrawals.filter { it.customerUid == cust.uid },
            onDismiss = { selectedCustomer = null },
            onSaveRate = { newRate, reason ->
                selectedCustomer = null
                onUpdateRate(cust.uid, newRate, reason)
            },
            onSaveReferral = { newCode, reason ->
                selectedCustomer = null
                onUpdateReferral(cust.uid, newCode, reason)
            }
        )
    }
}

@Composable
private fun CustomerDetailDialog(
    customer: CustomerProfile,
    isMainAdmin: Boolean,
    customerTransactions: List<SwipeTransaction>,
    customerWithdrawals: List<WithdrawalRequest>,
    onDismiss: () -> Unit,
    onSaveRate: (Double, String?) -> Unit,
    onSaveReferral: (String, String?) -> Unit,
) {
    val strings = LocalStrings.current
    var showRateEditor by remember { mutableStateOf(false) }
    var rateInput by remember { mutableStateOf(customer.commissionRatePercent.toString()) }
    var reasonInput by remember { mutableStateOf("") }
    var showReferralEditor by remember { mutableStateOf(false) }
    var refInput by remember { mutableStateOf(customer.referredByCode ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${customer.name} (${customer.customerId})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("${strings.mobileNumberLabel}: ${customer.mobileNumber}")
                if (!customer.address.isNullOrBlank()) Text("${strings.addressOptional}: ${customer.address}")
                Text("Referral Code: ${customer.referralCode}")
                Text("${strings.referredByLabel}: ${customer.referredByName ?: "-"} (${customer.referredByCustomerId ?: "-"})")
                Text("${strings.registeredOn}: ${Formatters.formatDateTime(customer.createdAt?.toDate()?.time)}")
                Text("${strings.lastLogin}: ${Formatters.formatDateTime(customer.lastLoginAt?.toDate()?.time)}")
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("${strings.rateLabel}: ${Formatters.formatPercent(customer.commissionRatePercent)}", fontWeight = FontWeight.Bold)
                Text("${strings.availableWalletBalance}: ${Formatters.formatInr(customer.walletAvailablePaise)}")
                Text("${strings.reservedBalance}: ${Formatters.formatInr(customer.walletReservedPaise)}")
                Text("${strings.totalCommissionEarned}: ${Formatters.formatInr(customer.totalCommissionEarnedPaise)}")
                Text("${strings.totalWithdrawn}: ${Formatters.formatInr(customer.totalWithdrawnPaise)}")

                if (isMainAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showRateEditor = !showRateEditor }) {
                            Text(strings.editRate)
                        }
                        OutlinedButton(onClick = { showReferralEditor = !showReferralEditor }) {
                            Text("Edit Referrer")
                        }
                    }
                }

                if (showRateEditor && isMainAdmin) {
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = { Text(strings.newRatePercentLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text(strings.reasonOptional) },
                        singleLine = true
                    )
                    Button(onClick = {
                        val parsed = rateInput.toDoubleOrNull()
                        if (parsed != null) onSaveRate(parsed, reasonInput.ifBlank { null })
                    }) {
                        Text(strings.save)
                    }
                }

                if (showReferralEditor && isMainAdmin) {
                    OutlinedTextField(
                        value = refInput,
                        onValueChange = { refInput = it.uppercase() },
                        label = { Text(strings.referralCodeOptional) },
                        singleLine = true
                    )
                    Button(onClick = {
                        if (refInput.isNotBlank()) onSaveReferral(refInput, "Admin referral update")
                    }) {
                        Text(strings.save)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Transactions (${customerTransactions.size})", fontWeight = FontWeight.Bold)
                customerTransactions.take(5).forEach { tx ->
                    Text(
                        "${tx.referenceNumber}: ${Formatters.formatInr(tx.amountPaise)} [${tx.status}]",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text("Withdrawals (${customerWithdrawals.size})", fontWeight = FontWeight.Bold)
                customerWithdrawals.take(5).forEach { w ->
                    Text(
                        "${Formatters.formatInr(w.requestedAmountPaise)} [${w.status}] ${w.payoutReceiptNumber ?: ""}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun AdminTransactionsTab(
    admin: AdminProfile,
    transactions: List<SwipeTransaction>,
    isBusy: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String, String?) -> Unit,
) {
    val strings = LocalStrings.current
    var filterStatus by remember { mutableStateOf("ALL") }
    var rejectTarget by remember { mutableStateOf<SwipeTransaction?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    val filtered = remember(transactions, filterStatus) {
        if (filterStatus == "ALL") transactions else transactions.filter { it.status == filterStatus }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { st ->
                item {
                    FilterChip(
                        selected = filterStatus == st,
                        onClick = { filterStatus = st },
                        label = { Text(st) }
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item { Text(strings.noData, color = AppColors.MutedText) }
            } else {
                items(filtered, key = { it.transactionId }) { tx ->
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
                                Text("${tx.referenceNumber}", style = MaterialTheme.typography.titleMedium)
                                StatusBadge(tx.status)
                            }
                            Text("${tx.customerName} (${tx.customerId})")
                            Text(
                                "${strings.amountLabel}: ${Formatters.formatInr(tx.amountPaise)}",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${strings.referredByLabel}: ${tx.referrerName ?: "None"} ${tx.referrerCustomerId?.let { "($it)" } ?: ""}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "${strings.commissionLabel}: ${Formatters.formatInr(tx.calculatedCommissionPaise)} (${Formatters.formatPercent(tx.applicableCommissionRatePercent)})",
                                color = AppColors.Emerald,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Entered by ${tx.createdByName} • ${Formatters.formatDateTime(tx.transactionDate?.toDate()?.time)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppColors.MutedText
                            )
                            if (tx.status == "PENDING") {
                                if (admin.isMainAdmin) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApprove(tx.transactionId) },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Emerald)
                                        ) {
                                            Text(strings.approve)
                                        }
                                        OutlinedButton(
                                            onClick = { rejectTarget = tx; rejectReason = "" },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red)
                                        ) {
                                            Text(strings.reject)
                                        }
                                    }
                                } else {
                                    Text(
                                        text = strings.pendingMainAdminNote,
                                        color = AppColors.Amber,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { tx ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("${strings.reject}: ${tx.referenceNumber}") },
            text = {
                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = { Text(strings.reasonOptional) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val id = tx.transactionId
                    rejectTarget = null
                    onReject(id, rejectReason.ifBlank { null })
                }) { Text(strings.reject) }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun AdminWithdrawalsTab(
    admin: AdminProfile,
    withdrawals: List<WithdrawalRequest>,
    isBusy: Boolean,
    onReview: (String, String, String?) -> Unit,
    onConfirmPayout: (String, Long, String?) -> Unit,
) {
    val strings = LocalStrings.current
    var filterStatus by remember { mutableStateOf("ALL") }
    var payoutTarget by remember { mutableStateOf<WithdrawalRequest?>(null) }
    var paidRupeesInput by remember { mutableStateOf("") }
    var payoutNote by remember { mutableStateOf("") }

    val filtered = remember(withdrawals, filterStatus) {
        if (filterStatus == "ALL") withdrawals else withdrawals.filter { it.status == filterStatus }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "PENDING", "APPROVED", "PAID", "REJECTED").forEach { st ->
                item {
                    FilterChip(
                        selected = filterStatus == st,
                        onClick = { filterStatus = st },
                        label = { Text(st) }
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item { Text(strings.noData, color = AppColors.MutedText) }
            } else {
                items(filtered, key = { it.withdrawalId }) { w ->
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
                                Text("${w.customerName} (${w.customerId})", style = MaterialTheme.typography.titleMedium)
                                StatusBadge(w.status)
                            }
                            Text(
                                "Requested: ${Formatters.formatInr(w.requestedAmountPaise)}",
                                fontWeight = FontWeight.Bold
                            )
                            if (w.status == "PAID") {
                                Text(
                                    "${strings.paidAmountLabel}: ${Formatters.formatInr(w.paidAmountPaise)} | ${strings.releasedAmountLabel}: ${Formatters.formatInr(w.releasedAmountPaise)}",
                                    color = AppColors.Emerald
                                )
                                Text(
                                    "${strings.receiptNumberLabel}: ${w.payoutReceiptNumber ?: "-"}",
                                    color = AppColors.Blue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${w.customerMobile} • ${Formatters.formatDateTime(w.createdAt?.toDate()?.time)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppColors.MutedText
                            )

                            if (admin.isMainAdmin) {
                                when (w.status) {
                                    "PENDING" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onReview(w.withdrawalId, "APPROVE", null) },
                                            enabled = !isBusy
                                        ) { Text(strings.approve) }
                                        OutlinedButton(
                                            onClick = { onReview(w.withdrawalId, "REJECT", "Rejected by admin") },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red)
                                        ) { Text(strings.reject) }
                                    }
                                    "APPROVED" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                payoutTarget = w
                                                paidRupeesInput = String.format("%.2f", w.reservedAmountPaise / 100.0)
                                                payoutNote = ""
                                            },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Emerald)
                                        ) { Text(strings.confirmCashPayout) }
                                        OutlinedButton(
                                            onClick = { onReview(w.withdrawalId, "REJECT", "Cancelled before payout") },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red)
                                        ) { Text(strings.reject) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    payoutTarget?.let { w ->
        AlertDialog(
            onDismissRequest = { payoutTarget = null },
            title = { Text(strings.confirmCashPayout) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${w.customerName} (${w.customerId})")
                    Text("Reserved: ${Formatters.formatInr(w.reservedAmountPaise)}")
                    OutlinedTextField(
                        value = paidRupeesInput,
                        onValueChange = { paidRupeesInput = it },
                        label = { Text(strings.actualCashPaidLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = payoutNote,
                        onValueChange = { payoutNote = it },
                        label = { Text(strings.adminNoteOptional) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paise = Formatters.rupeesInputToPaise(paidRupeesInput)
                    if (paise != null && paise <= w.reservedAmountPaise) {
                        val id = w.withdrawalId
                        payoutTarget = null
                        onConfirmPayout(id, paise, payoutNote.ifBlank { null })
                    }
                }) { Text(strings.confirmPaidButton) }
            },
            dismissButton = {
                TextButton(onClick = { payoutTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun AdminReportsAndStaffTab(
    admin: AdminProfile,
    currentLanguage: AppLanguage,
    staffList: List<AdminProfile>,
    report: GeneratedReport?,
    isBusy: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onLoadReport: (reportType: String, customerId: String?) -> Unit,
    onUpsertStaff: (name: String, mobile: String, role: String, active: Boolean) -> Unit,
    onLogout: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    val allReportTypes = remember(admin.isMainAdmin) {
        buildList {
            add("DAILY_TRANSACTIONS")
            add("WEEKLY_TRANSACTIONS")
            add("MONTHLY_TRANSACTIONS")
            add("CUSTOMER_TRANSACTIONS")
            add("CUSTOMER_COMMISSION")
            add("REFERRAL_PERFORMANCE")
            add("PENDING_COMMISSIONS")
            add("COMPLETED_COMMISSIONS")
            if (admin.isMainAdmin) {
                add("WITHDRAWAL_REQUESTS")
                add("COMPLETED_PAYOUTS")
                add("STAFF_ACTIVITY")
                add("COMMISSION_RATE_CHANGES")
            }
        }
    }

    var selectedReportType by remember { mutableStateOf(allReportTypes.first()) }
    var filterCustId by remember { mutableStateOf("") }
    var showAddStaffDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.navReports, style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(allReportTypes) { rType ->
                            FilterChip(
                                selected = selectedReportType == rType,
                                onClick = { selectedReportType = rType },
                                label = { Text(rType.replace("_", " ")) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = filterCustId,
                        onValueChange = { filterCustId = it.uppercase() },
                        label = { Text("${strings.customerIdLabel} (${strings.reasonOptional})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onLoadReport(selectedReportType, filterCustId.ifBlank { null }) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.generateReport)
                        }
                        if (report != null && report.csvContent.isNotBlank()) {
                            OutlinedButton(
                                onClick = { exportCsvReport(context, report) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.exportCsv)
                            }
                        }
                    }
                }
            }
        }

        if (report != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${report.reportType} (${report.rows.size} rows)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            report.columns.forEach { col ->
                                Text(
                                    text = col,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                        }
                        HorizontalDivider()
                        report.rows.take(100).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { cell ->
                                    Text(text = cell, modifier = Modifier.width(120.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (admin.isMainAdmin) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.staffManagement, style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { showAddStaffDialog = true }) {
                                Text(strings.addStaffMember)
                            }
                        }
                        staffList.forEach { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${s.name} (${s.role})", fontWeight = FontWeight.SemiBold)
                                    Text(s.mobileNumber, style = MaterialTheme.typography.bodyMedium, color = AppColors.MutedText)
                                }
                                StatusBadge(if (s.active) "ACTIVE" else "REJECTED")
                            }
                        }
                    }
                }
            }
        }

        item {
            LanguageSelectorCard(
                currentLanguage = currentLanguage,
                onSelectLanguage = onSelectLanguage
            )
        }

        item {
            OutlinedButton(
                onClick = onLogout,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.logout)
            }
        }
    }

    if (showAddStaffDialog) {
        AddStaffDialog(
            onDismiss = { showAddStaffDialog = false },
            onSave = { name, mobile, role, active ->
                showAddStaffDialog = false
                onUpsertStaff(name, mobile, role, active)
            }
        )
    }
}

private fun exportCsvReport(context: Context, report: GeneratedReport) {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    val file = File(dir, "${report.reportType.lowercase()}_${System.currentTimeMillis()}.csv")
    file.writeText(report.csvContent)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export Report CSV"))
}

@Composable
private fun AddCustomerDialog(
    isMainAdmin: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, mobile: String, address: String?, refCode: String?, rate: Double?) -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var refCode by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("0.1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addCustomer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.fullName) }, singleLine = true)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text(strings.mobileNumberLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.addressOptional) }, singleLine = true)
                OutlinedTextField(value = refCode, onValueChange = { refCode = it.uppercase() }, label = { Text(strings.referralCodeOptional) }, singleLine = true)
                if (isMainAdmin) {
                    OutlinedTextField(
                        value = rate,
                        onValueChange = { rate = it },
                        label = { Text(strings.newRatePercentLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedRate = if (isMainAdmin) rate.toDoubleOrNull() else null
                if (name.trim().length >= 2 && mobile.trim().length >= 10) {
                    onSave(name, mobile, address.ifBlank { null }, refCode.ifBlank { null }, parsedRate)
                }
            }) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTransactionDialog(
    customers: List<CustomerProfile>,
    onDismiss: () -> Unit,
    onSubmit: (custUid: String, refNo: String, dateMillis: Long, amountPaise: Long, notes: String?) -> Unit
) {
    val strings = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }
    var selectedCust by remember { mutableStateOf(customers.firstOrNull()) }
    var refNo by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountRupees by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addTransaction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(strings.cardSecurityWarning, color = AppColors.Red, style = MaterialTheme.typography.labelMedium)
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = selectedCust?.let { "${it.name} (${it.customerId})" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.selectCustomer) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        customers.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.name} (${c.customerId}) - ${c.mobileNumber}") },
                                onClick = {
                                    selectedCust = c
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                selectedCust?.let { cust ->
                    Text(
                        text = "${strings.referredByLabel}: ${cust.referredByName ?: "None"} ${cust.referredByCustomerId?.let { "($it)" } ?: ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.MutedText
                    )
                }
                OutlinedTextField(
                    value = refNo,
                    onValueChange = { refNo = it; localError = null },
                    label = { Text(strings.referenceNo) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = Formatters.formatDateOnly(selectedDateMillis),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(strings.txDateLabel) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = strings.txDateLabel)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                )
                OutlinedTextField(
                    value = amountRupees,
                    onValueChange = { amountRupees = it; localError = null },
                    label = { Text("${strings.amountLabel} (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; localError = null },
                    label = { Text(strings.txNotesOptional) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!localError.isNullOrBlank()) {
                    Text(localError!!, color = AppColors.Red, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cust = selectedCust
                val paise = Formatters.rupeesInputToPaise(amountRupees)
                if (cust == null) {
                    localError = strings.selectCustomer
                } else if (refNo.trim().length < 3) {
                    localError = "Enter reference number"
                } else if (Formatters.containsSensitiveCardDigits(refNo) || Formatters.containsSensitiveCardDigits(notes)) {
                    localError = strings.cardSecurityWarning
                } else if (paise == null) {
                    localError = "Enter valid amount"
                } else {
                    onSubmit(cust.uid, refNo, selectedDateMillis, paise, notes.ifBlank { null })
                }
            }) { Text(strings.submitForApproval) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { selectedDateMillis = it }
                    showDatePicker = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) }
            }
        ) {
            DatePicker(state = dateState)
        }
    }
}

@Composable
private fun AddStaffDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, mobile: String, role: String, active: Boolean) -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("STAFF_ADMIN") }
    var active by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addStaffMember) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.fullName) }, singleLine = true)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text(strings.mobileNumberLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = role == "STAFF_ADMIN",
                        onClick = { role = "STAFF_ADMIN" },
                        label = { Text("STAFF") }
                    )
                    FilterChip(
                        selected = role == "MAIN_ADMIN",
                        onClick = { role = "MAIN_ADMIN" },
                        label = { Text("MAIN ADMIN") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (active) strings.activeLabel else strings.inactiveLabel)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.trim().length >= 2 && mobile.trim().length >= 10) {
                    onSave(name, mobile, role, active)
                }
            }) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
