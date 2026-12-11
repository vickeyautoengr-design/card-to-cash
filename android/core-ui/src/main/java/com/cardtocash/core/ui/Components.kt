package com.cardtocash.core.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cardtocash.core.firebase.OtpUiState
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LocalAppLanguage
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandedTopBar(
    title: String,
    subtitle: String? = null,
    onToggleLanguage: () -> Unit,
    onRefresh: (() -> Unit)? = null,
) {
    val strings = LocalStrings.current
    TopAppBar(
        title = {
            Column {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        actions = {
            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                }
            }
            TextButton(onClick = onToggleLanguage) {
                Icon(
                    Icons.Default.Language,
                    contentDescription = strings.languageLabel,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = strings.switchLangButton,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
fun StatusBadge(status: String) {
    val strings = LocalStrings.current
    val (bg, fg, label) = when (status.uppercase()) {
        "APPROVED", "ACTIVE" -> Triple(AppColors.EmeraldBg, AppColors.Emerald,
            if (status.uppercase() == "ACTIVE") strings.statusActive else strings.statusApproved)
        "PAID" -> Triple(AppColors.BlueBg, AppColors.Blue, strings.statusPaid)
        "PENDING" -> Triple(AppColors.AmberBg, AppColors.Amber, strings.statusPending)
        "REJECTED" -> Triple(AppColors.RedBg, AppColors.Red, strings.statusRejected)
        "CANCELLED" -> Triple(AppColors.SurfaceVariant, AppColors.MutedText, strings.statusCancelled)
        else -> Triple(AppColors.SurfaceVariant, AppColors.MutedText, status)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = AppColors.MutedText
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = valueColor
            )
        }
    }
}

@Composable
fun LanguageSelectorCard(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = strings.languageLabel, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    val selected = lang == currentLanguage
                    if (selected) {
                        Button(onClick = { onSelectLanguage(lang) }) {
                            Text(lang.displayName)
                        }
                    } else {
                        OutlinedButton(onClick = { onSelectLanguage(lang) }) {
                            Text(lang.displayName)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhoneOtpLoginScreen(
    title: String,
    subtitle: String,
    otpState: OtpUiState,
    errorMessage: String?,
    onToggleLanguage: () -> Unit,
    onSendOtp: (activity: Activity, phoneE164: String) -> Unit,
    onVerifyOtp: (verificationId: String, code: String) -> Unit,
    onResendOtp: (activity: Activity, phoneE164: String) -> Unit,
    onResetPhone: () -> Unit,
) {
    val strings = LocalStrings.current
    val currentLang = LocalAppLanguage.current
    val context = LocalContext.current
    val activity = context as? Activity

    var phoneInput by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        BrandedTopBar(
            title = title,
            onToggleLanguage = onToggleLanguage
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(text = strings.loginTitle, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.MutedText
                    )
                    Spacer(Modifier.height(18.dp))

                    when (otpState) {
                        OtpUiState.EnterPhone, OtpUiState.SendingOtp -> {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = {
                                    phoneInput = it
                                    localError = null
                                },
                                label = { Text(strings.mobileNumberLabel) },
                                placeholder = { Text(strings.mobileHint) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = otpState != OtpUiState.SendingOtp
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    val normalized = Formatters.normalizeMobileInput(phoneInput)
                                    if (normalized == null) {
                                        localError = strings.invalidMobileError
                                    } else if (activity != null) {
                                        localError = null
                                        onSendOtp(activity, normalized)
                                    }
                                },
                                enabled = otpState != OtpUiState.SendingOtp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (otpState == OtpUiState.SendingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.height(20.dp).width(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(strings.sendOtp)
                                }
                            }
                        }

                        is OtpUiState.EnterCode, OtpUiState.VerifyingOtp -> {
                            val phone = (otpState as? OtpUiState.EnterCode)?.phoneE164 ?: phoneInput
                            val verId = (otpState as? OtpUiState.EnterCode)?.verificationId ?: ""

                            Text(
                                text = "${strings.mobileNumberLabel}: $phone",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = otpInput,
                                onValueChange = {
                                    if (it.length <= 6 && it.all(Char::isDigit)) {
                                        otpInput = it
                                        localError = null
                                    }
                                },
                                label = { Text(strings.otpLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = otpState != OtpUiState.VerifyingOtp
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    if (otpInput.length != 6) {
                                        localError = strings.invalidOtpError
                                    } else {
                                        localError = null
                                        onVerifyOtp(verId, otpInput)
                                    }
                                },
                                enabled = otpState != OtpUiState.VerifyingOtp && verId.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (otpState == OtpUiState.VerifyingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.height(20.dp).width(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(strings.verifyOtp)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    otpInput = ""
                                    onResetPhone()
                                }) {
                                    Text(strings.changeNumber)
                                }
                                TextButton(onClick = {
                                    if (activity != null && phone.isNotBlank()) {
                                        onResendOtp(activity, phone)
                                    }
                                }) {
                                    Text(strings.resendOtp)
                                }
                            }
                        }
                    }

                    val shownError = localError ?: errorMessage
                    if (!shownError.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = shownError,
                            color = AppColors.Red,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${strings.languageLabel}: ${currentLang.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.MutedText
                    )
                }
            }
        }
    }
}

@Composable
fun LoadingScreen(message: String = "Loading...") {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
