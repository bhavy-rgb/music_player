package app.scorp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scorp.mail.MailConfig
import app.scorp.mail.MailSecurity
import app.scorp.state.ScorpViewModel
import app.scorp.state.SessionStage
import app.scorp.theme.ScorpFonts
import app.scorp.ui.GhostButton
import app.scorp.ui.Hairline
import app.scorp.ui.LocalScorp
import app.scorp.ui.ScorpButton
import app.scorp.ui.ScorpTextField
import app.scorp.ui.SectionLabel
import app.scorp.ui.backdrop.BackdropMood
import app.scorp.ui.backdrop.CinematicBackdrop
import app.scorp.ui.backdrop.rememberLandingProgress

/**
 * The door.
 *
 * Three states share one layout: create the account, unlock it, or reset it
 * after a forgotten password. Every state explains what happens next rather
 * than only asking for a value.
 */
@Composable
fun LockScreen(vm: ScorpViewModel) {
    val palette = LocalScorp.current
    val session by vm.session.collectAsState()
    val settings by vm.settings.collectAsState()
    val landing = rememberLandingProgress(
        target = 0.34f,
        durationMs = 5_200,
        reducedMotion = settings.reducedMotion,
    )

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    var host by remember { mutableStateOf("smtp.gmail.com") }
    var port by remember { mutableStateOf("587") }
    var mailUser by remember { mutableStateOf("") }
    var mailPassword by remember { mutableStateOf("") }
    var fromAddress by remember { mutableStateOf("") }
    var security by remember { mutableStateOf(MailSecurity.STARTTLS) }

    Box(Modifier.fillMaxSize().background(palette.base)) {
        CinematicBackdrop(progress = landing, mood = BackdropMood.Login)

    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .width(360.dp)
                .fillMaxHeight()
                .background(palette.raised.copy(alpha = 0.88f))
                .padding(horizontal = 34.dp, vertical = 40.dp),
        ) {
            Text(
                "Scorp",
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = ScorpFonts.display),
                color = palette.text,
            )
            Spacer(Modifier.height(6.dp))
            Text("LOCAL MUSIC PLAYER", style = MaterialTheme.typography.labelSmall, color = palette.faint)
            Spacer(Modifier.height(40.dp))

            Text(
                when {
                    session.stage == SessionStage.SETUP -> "Set up your account"
                    session.resetMode -> "Reset your password"
                    session.awaitingOtp -> "One more step"
                    else -> "Welcome back"
                },
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    session.stage == SessionStage.SETUP ->
                        "Your library is encrypted with this password. The email address receives a six-digit code each time you unlock Scorp on this machine."
                    session.resetMode ->
                        "A code goes to your account email. Resetting replaces the key that encrypts your library, so the index and saved playlists are cleared. Your audio files are untouched."
                    session.awaitingOtp ->
                        "Enter the code from the email to finish unlocking. It expires in five minutes."
                    else -> "Enter your password, then the code Scorp emails you."
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
            Spacer(Modifier.height(24.dp))

            if (session.stage == SessionStage.SETUP) {
                Note("Scorp has no server. Codes are sent through your own mail account, so no one else ever holds a key.")
            } else {
                Note("Forgot the password? Reset it with a code. The library index is encrypted, so a reset clears it.")
            }
        }

        Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))

        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 48.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                session.stage == SessionStage.SETUP -> SetupForm(
                    email, { email = it },
                    password, { password = it },
                    confirm, { confirm = it },
                    host, { host = it },
                    port, { port = it },
                    mailUser, { mailUser = it },
                    mailPassword, { mailPassword = it },
                    fromAddress, { fromAddress = it },
                    security, { security = it },
                    busy = session.busy,
                    onCreate = {
                        vm.createAccount(
                            email = email,
                            password = password,
                            confirm = confirm,
                            mail = MailConfig(
                                host = host.trim(),
                                port = port.toIntOrNull() ?: 587,
                                username = mailUser.trim(),
                                fromAddress = fromAddress.trim().ifBlank { mailUser.trim() },
                                security = security,
                                enabled = true,
                            ),
                            mailPassword = mailPassword,
                        )
                    },
                )

                session.awaitingOtp -> OtpForm(
                    code = code,
                    onCodeChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                    email = session.email,
                    busy = session.busy,
                    cooldownMs = session.cooldownMs,
                    onSubmit = { vm.submitOtp(code) },
                    onResend = { vm.resendOtp() },
                    onBack = { vm.cancelOtp() },
                )

                session.resetMode && session.otpVerified -> NewPasswordForm(
                    password = password,
                    onPassword = { password = it },
                    confirm = confirm,
                    onConfirm = { confirm = it },
                    busy = session.busy,
                    onSubmit = { vm.submitNewPassword(password, confirm) },
                )

                else -> UnlockForm(
                    email = session.email,
                    password = password,
                    onPassword = { password = it },
                    busy = session.busy,
                    onUnlock = { vm.unlock(password) },
                    onReset = { vm.beginReset() },
                )
            }

            session.info?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = palette.positive)
            }
            session.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = palette.alert)
            }
        }
    }
    }
}

@Composable
private fun SetupForm(
    email: String, onEmail: (String) -> Unit,
    password: String, onPassword: (String) -> Unit,
    confirm: String, onConfirm: (String) -> Unit,
    host: String, onHost: (String) -> Unit,
    port: String, onPort: (String) -> Unit,
    mailUser: String, onMailUser: (String) -> Unit,
    mailPassword: String, onMailPassword: (String) -> Unit,
    fromAddress: String, onFromAddress: (String) -> Unit,
    security: MailSecurity, onSecurity: (MailSecurity) -> Unit,
    busy: Boolean,
    onCreate: () -> Unit,
) {
    val palette = LocalScorp.current

    SectionLabel("Your account")
    Field("Email address", email, onEmail)
    Field("Password", password, onPassword, secret = true)
    Field("Repeat password", confirm, onConfirm, secret = true)
    Text(
        "At least 10 characters. This password encrypts your library index, so it cannot be recovered without a reset.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.faint,
    )

    Spacer(Modifier.height(14.dp))
    Hairline()
    Spacer(Modifier.height(14.dp))

    SectionLabel("Email delivery")
    Text(
        "Codes are sent from your own mailbox. For Gmail, create an app password; your normal password will not work.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field("SMTP host", host, onHost, modifier = Modifier.weight(1f))
        Field("Port", port, onPort, modifier = Modifier.width(110.dp), numeric = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field("Mail username", mailUser, onMailUser, modifier = Modifier.weight(1f))
        Field("App password", mailPassword, onMailPassword, modifier = Modifier.weight(1f), secret = true)
    }
    if (mailUser.isNotBlank() && !mailUser.contains("@")) {
        Text(
            "This has to be the full address, like name@gmail.com. Gmail rejects a display name.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.alert,
        )
    } else {
        Text(
            "Gmail needs an app password of 16 characters, not your account password.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.faint,
        )
    }
    Field("From address (optional)", fromAddress, onFromAddress)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MailSecurity.entries.forEach { mode ->
            ScorpButton(
                label = when (mode) {
                    MailSecurity.STARTTLS -> "STARTTLS"
                    MailSecurity.SSL -> "SSL"
                    MailSecurity.NONE -> "None"
                },
                onClick = { onSecurity(mode) },
                primary = security == mode,
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    ScorpButton(
        label = if (busy) "Sending the code" else "Create account and send code",
        onClick = onCreate,
        primary = true,
        enabled = !busy,
    )
}

@Composable
private fun UnlockForm(
    email: String,
    password: String,
    onPassword: (String) -> Unit,
    busy: Boolean,
    onUnlock: () -> Unit,
    onReset: () -> Unit,
) {
    val palette = LocalScorp.current

    SectionLabel("Signed in as")
    Text(email.ifBlank { "no account" }, style = MaterialTheme.typography.titleMedium, color = palette.text)
    Spacer(Modifier.height(6.dp))
    Field("Password", password, onPassword, secret = true)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ScorpButton(
            label = if (busy) "Checking" else "Continue",
            onClick = onUnlock,
            primary = true,
            enabled = !busy,
        )
        GhostButton("Forgot password", onClick = onReset, enabled = !busy)
    }
}

@Composable
private fun OtpForm(
    code: String,
    onCodeChange: (String) -> Unit,
    email: String,
    busy: Boolean,
    cooldownMs: Long,
    onSubmit: () -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalScorp.current

    SectionLabel("Code sent to")
    Text(email, style = MaterialTheme.typography.titleMedium, color = palette.text)
    Spacer(Modifier.height(6.dp))

    BasicTextField(
        value = code,
        onValueChange = onCodeChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.displaySmall.copy(
            color = palette.text,
            fontFamily = ScorpFonts.numeric,
            letterSpacing = 10.sp,
        ),
        cursorBrush = SolidColor(palette.accent),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .background(palette.raised, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (code.isEmpty()) {
                    Text("000000", style = MaterialTheme.typography.displaySmall, color = palette.faint)
                }
                inner()
            }
        },
    )

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ScorpButton(
            label = if (busy) "Checking" else "Verify and open",
            onClick = onSubmit,
            primary = true,
            enabled = !busy && code.length == 6,
        )
        GhostButton(
            label = if (cooldownMs > 0) "Resend in ${cooldownMs / 1000}s" else "Resend code",
            onClick = onResend,
            enabled = !busy && cooldownMs <= 0,
        )
        GhostButton("Back", onClick = onBack, enabled = !busy)
    }
}

@Composable
private fun NewPasswordForm(
    password: String,
    onPassword: (String) -> Unit,
    confirm: String,
    onConfirm: (String) -> Unit,
    busy: Boolean,
    onSubmit: () -> Unit,
) {
    val palette = LocalScorp.current

    SectionLabel("New password")
    Field("Password", password, onPassword, secret = true)
    Field("Repeat password", confirm, onConfirm, secret = true)
    Text(
        "Resetting clears the encrypted library index and saved playlists. Your audio files stay where they are.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.alert,
    )
    Spacer(Modifier.height(6.dp))
    ScorpButton(
        label = if (busy) "Saving" else "Set password and open",
        onClick = onSubmit,
        primary = true,
        enabled = !busy,
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    numeric: Boolean = false,
) {
    val palette = LocalScorp.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.muted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = palette.text,
                fontFamily = if (numeric) ScorpFonts.numeric else ScorpFonts.ui,
            ),
            cursorBrush = SolidColor(palette.accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(palette.raised, RoundedCornerShape(6.dp))
                        .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    if (value.isEmpty()) {
                        Text("", style = MaterialTheme.typography.bodyMedium)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun Note(text: String) {
    val palette = LocalScorp.current
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(2.dp).height(34.dp).background(palette.accentDim))
        Text(text, style = MaterialTheme.typography.bodySmall, color = palette.faint)
    }
}
