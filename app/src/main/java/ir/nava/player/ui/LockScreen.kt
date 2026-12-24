package ir.nava.player.ui

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import ir.nava.player.R
import ir.nava.player.security.AppLock
import ir.nava.player.ui.theme.LocalNavaAccent
import kotlinx.coroutines.delay

private const val PIN_LENGTH = 4

/**
 * Full-screen gate shown before the library when the app lock is on.
 * Fingerprint is offered first, with a 4-digit PIN keypad as fallback.
 * Failed attempts and the cooldown are persisted, so closing and reopening
 * the app cannot bypass them.
 */
@Composable
fun AppLockScreen(
    lock: AppLock,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val accent = LocalNavaAccent.current.primary
    val vibrator = remember {
        runCatching { context.getSystemService(Vibrator::class.java) }.getOrNull()
    }

    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableIntStateOf(lock.failedAttempts) }
    var biometricBusy by remember { mutableStateOf(false) }
    var cooldownUntil by remember { mutableLongStateOf(lock.lockoutUntil) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val coolingDown = cooldownUntil > now
    val cooldownLeft = ((cooldownUntil - now) / 1000L).coerceAtLeast(0L)

    LaunchedEffect(cooldownUntil) {
        while (cooldownUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(300)
        }
        now = System.currentTimeMillis()
        pin = ""
        error = null
    }

    fun buzz(ms: Long = 18L) {
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    val biometricAvailable = remember {
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    val prompt = remember(activity) {
        if (activity == null) null else BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    biometricBusy = false
                    lock.resetFailures()
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    biometricBusy = false
                    if (errorCode == BiometricPrompt.ERROR_LOCKOUT ||
                        errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                    ) {
                        error = "حسگر موقتاً قفل شده؛ با رمز وارد شو."
                    }
                }

                override fun onAuthenticationFailed() {
                    error = "اثر انگشت شناسایی نشد."
                }
            }
        )
    }

    val promptInfo = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("باز کردن آوا پلیر")
            .setSubtitle("اثر انگشت را روی حسگر بگذارید")
            .setNegativeButtonText("استفاده از رمز")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setConfirmationRequired(false)
            .build()
    }

    fun askFingerprint() {
        if (prompt == null || biometricBusy) return
        biometricBusy = true
        runCatching { prompt.authenticate(promptInfo) }
            .onFailure { biometricBusy = false }
    }

    DisposableEffect(Unit) {
        onDispose { runCatching { prompt?.cancelAuthentication() } }
    }

    LaunchedEffect(Unit) {
        if (lock.biometricEnabled && biometricAvailable) {
            delay(350)
            askFingerprint()
        }
    }

    fun submit(value: String) {
        if (value.length < PIN_LENGTH || coolingDown) return
        if (lock.verifyPin(value)) {
            buzz(30)
            lock.resetFailures()
            onUnlocked()
        } else {
            buzz(45)
            attempts++
            lock.failedAttempts = attempts
            pin = ""
            if (attempts >= 5) {
                attempts = 0
                lock.failedAttempts = 0
                cooldownUntil = System.currentTimeMillis() + 30_000L
                lock.lockoutUntil = cooldownUntil
                error = "پنج بار اشتباه شد؛ ۳۰ ثانیه صبر کن."
            } else {
                error = "رمز اشتباه است. ${5 - attempts} تلاش دیگر مانده."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1220), Color(0xFF0A0F18), Color(0xFF05080D))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.5f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.9f),
                    radius = size.width * 0.7f
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.85f, size.height * 0.9f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 30.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.55f))

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.nava_logo),
                    contentDescription = null,
                    modifier = Modifier.size(58.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "آوا پلیر",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "برنامه قفل است",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }

            Spacer(Modifier.height(26.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(PIN_LENGTH) { index ->
                    val filled = pin.length > index
                    Box(
                        modifier = Modifier
                            .size(if (filled) 16.dp else 14.dp)
                            .clip(CircleShape)
                            .background(if (filled) accent else Color.White.copy(alpha = 0.16f))
                            .border(
                                1.5.dp,
                                if (filled) accent else Color.White.copy(alpha = 0.42f),
                                CircleShape
                            )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = error ?: "رمز چهاررقمی را وارد کن",
                style = MaterialTheme.typography.bodySmall,
                color = if (error != null) Color(0xFFFFB4B4) else Color.White.copy(alpha = 0.62f),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(0.45f))

            if (coolingDown) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "برای تلاش دوباره ${cooldownLeft + 1} ثانیه صبر کن",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Keypad(
                    onDigit = { digit ->
                        if (pin.length < PIN_LENGTH) {
                            buzz()
                            error = null
                            pin += digit
                            if (pin.length == PIN_LENGTH) submit(pin)
                        }
                    },
                    onBackspace = {
                        if (pin.isNotEmpty()) {
                            buzz()
                            pin = pin.dropLast(1)
                        }
                        error = null
                    },
                    biometricEnabled = lock.biometricEnabled && biometricAvailable,
                    biometricBusy = biometricBusy,
                    onBiometric = { askFingerprint() }
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "رمز فقط روی همین گوشی و به‌صورت هش ذخیره می‌شود",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.42f),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun Keypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    biometricEnabled: Boolean,
    biometricBusy: Boolean,
    onBiometric: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("bio", "0", "back")
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { key ->
                    when (key) {
                        "bio" -> Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable(enabled = biometricEnabled && !biometricBusy) {
                                    onBiometric()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (biometricEnabled) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = "ورود با اثر انگشت",
                                    tint = Color.White.copy(
                                        alpha = if (biometricBusy) 0.35f else 0.9f
                                    ),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        "back" -> Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable { onBackspace() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Backspace,
                                contentDescription = "پاک کردن",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        else -> Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable { onDigit(key) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = key,
                                color = Color.White,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
