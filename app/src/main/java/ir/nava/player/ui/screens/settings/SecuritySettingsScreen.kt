package ir.nava.player.ui.screens.settings

import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ir.nava.player.security.AppLock
import ir.nava.player.security.LockBus
import ir.nava.player.ui.components.SettingsActionPill
import ir.nava.player.ui.components.SettingsGroup
import ir.nava.player.ui.components.SettingsPage
import ir.nava.player.ui.components.SettingsSectionHint
import ir.nava.player.ui.components.SettingsSwitchRow

private enum class PinMode { CREATE, CHANGE, REMOVE }

/**
 * Security page. The app lock lives here on its own, separate from the
 * privacy policy, with fingerprint, auto-lock and PIN management.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lock = remember { AppLock(context) }

    var lockEnabled by remember { mutableStateOf(lock.isEnabled) }
    var biometricEnabled by remember { mutableStateOf(lock.biometricEnabled) }
    var autoLockSeconds by remember { mutableIntStateOf(lock.autoLockSeconds) }
    var pinMode by remember { mutableStateOf<PinMode?>(null) }

    val biometricAvailable = remember {
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    SettingsPage(
        title = "قفل و امنیت",
        subtitle = "قفل برنامه، اثر انگشت و رمز ورود",
        onBack = onBack
    ) {
        SettingsGroup(title = "قفل برنامه") {
            SettingsSwitchRow(
                icon = Icons.Filled.Shield,
                title = "قفل کردن برنامه",
                subtitle = if (lockEnabled) {
                    "برای باز کردن آوا، رمز یا اثر انگشت لازم است"
                } else {
                    "برنامه بدون پرسیدن رمز باز می‌شود"
                },
                checked = lockEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        if (lock.hasPin) {
                            lock.setEnabled(true)
                            lockEnabled = true
                        } else {
                            pinMode = PinMode.CREATE
                        }
                    } else {
                        // Turning the lock off still needs the PIN, otherwise
                        // anyone holding the phone could just switch it off.
                        pinMode = PinMode.REMOVE
                    }
                }
            )

            if (lockEnabled) {
                Spacer(Modifier.height(6.dp))
                SettingsSwitchRow(
                    icon = Icons.Filled.Fingerprint,
                    title = "ورود با اثر انگشت",
                    subtitle = if (biometricAvailable) {
                        "کنار رمز، با انگشت یا چهره هم باز می‌شود"
                    } else {
                        "این گوشی حسگر اثر انگشت ثبت‌شده ندارد"
                    },
                    checked = biometricEnabled && biometricAvailable,
                    enabled = biometricAvailable,
                    onCheckedChange = { value ->
                        biometricEnabled = value
                        lock.biometricEnabled = value
                    }
                )
            }
        }

        if (lockEnabled) {
            Spacer(Modifier.height(14.dp))
            SettingsGroup(title = "قفل خودکار") {
                Text(
                    text = "اگر از برنامه بیرون بروی، بعد از این مدت دوباره رمز می‌خواهد:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0 to "فوری",
                        15 to "۱۵ ثانیه",
                        60 to "۱ دقیقه",
                        300 to "۵ دقیقه",
                        1800 to "۳۰ دقیقه"
                    ).forEach { (seconds, label) ->
                        FilterChip(
                            selected = autoLockSeconds == seconds,
                            onClick = {
                                autoLockSeconds = seconds
                                lock.autoLockSeconds = seconds
                            },
                            label = { Text(label) }
                        )
                    }
                }
                SettingsSectionHint(
                    "«فوری» یعنی به‌محض رفتن به برنامهٔ دیگر، قفل فعال می‌شود."
                )
            }

            Spacer(Modifier.height(14.dp))
            SettingsGroup(title = "رمز ورود") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsActionPill(
                        icon = Icons.Filled.Password,
                        label = "تغییر رمز",
                        modifier = Modifier.weight(1f),
                        onClick = { pinMode = PinMode.CHANGE }
                    )
                    SettingsActionPill(
                        icon = Icons.Filled.LockOpen,
                        label = "قفل کن الان",
                        modifier = Modifier.weight(1f),
                        onClick = { LockBus.requestLock() }
                    )
                }
                Spacer(Modifier.height(8.dp))
                SettingsSectionHint(
                    "برای خاموش‌کردن قفل، رمز فعلی پرسیده می‌شود."
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "رمز به‌صورت هش ذخیره می‌شود",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "رمز خام هیچ‌جا نگه داشته نمی‌شود و از گوشی خارج نمی‌شود. بعد از پنج تلاش اشتباه، ورود ۳۰ ثانیه قفل می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    pinMode?.let { mode ->
        PinDialog(
            mode = mode,
            lock = lock,
            onDismiss = { pinMode = null },
            onDone = {
                pinMode = null
                lockEnabled = lock.isEnabled
                biometricEnabled = lock.biometricEnabled
            }
        )
    }
}

@Composable
private fun PinDialog(
    mode: PinMode,
    lock: AppLock,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    var current by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val needsCurrent = mode != PinMode.CREATE
    val needsNew = mode != PinMode.REMOVE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (mode) {
                    PinMode.CREATE -> "ساختن رمز قفل"
                    PinMode.CHANGE -> "تغییر رمز قفل"
                    PinMode.REMOVE -> "خاموش کردن قفل"
                }
            )
        },
        text = {
            Column {
                Text(
                    text = when (mode) {
                        PinMode.CREATE -> "یک رمز چهاررقمی انتخاب کن."
                        PinMode.CHANGE -> "اول رمز فعلی، بعد رمز تازه را وارد کن."
                        PinMode.REMOVE -> "برای خاموش کردن قفل، رمز فعلی را وارد کن."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                if (needsCurrent) {
                    PinField(
                        value = current,
                        label = "رمز فعلی",
                        onValueChange = {
                            current = it
                            error = null
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (needsNew) {
                    PinField(
                        value = first,
                        label = if (mode == PinMode.CHANGE) "رمز جدید" else "رمز",
                        onValueChange = {
                            first = it
                            error = null
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    PinField(
                        value = second,
                        label = "تکرار رمز",
                        onValueChange = {
                            second = it
                            error = null
                        }
                    )
                }

                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    needsCurrent && current.length != 4 ->
                        error = "رمز فعلی باید چهار رقم باشد."
                    needsCurrent && !lock.verifyPin(current) ->
                        error = "رمز فعلی درست نیست."
                    needsNew && first.length != 4 ->
                        error = "رمز باید چهار رقم باشد."
                    needsNew && first != second ->
                        error = "دو رمز یکسان نیستند."
                    else -> when (mode) {
                        PinMode.CREATE, PinMode.CHANGE -> {
                            lock.setPin(first)
                            lock.setEnabled(true)
                            lock.resetFailures()
                            onDone()
                        }
                        PinMode.REMOVE -> {
                            lock.clearPin()
                            onDone()
                        }
                    }
                }
            }) {
                Text(if (mode == PinMode.REMOVE) "خاموش کن" else "ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun PinField(value: String, label: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { c -> c.isDigit() }.take(4)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
