package com.josh.kandong

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Public-build sign-up / sign-in (series styling, one compact
 * screen, simple copy). Account required once; afterwards the
 * session persists and scanning works fully offline. Consent
 * checkbox is required to create an account (email or Google).
 * Privacy promise, shown on screen: scans, history and saved
 * words stay on the phone and are never uploaded.
 */
@Composable
fun AuthScreen(th: Theme, onSignedIn: (AuthSession) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = remember { FirebaseConfig.load(context) }
    var createMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun fail(t: Throwable) {
        busy = false
        error = (t as? AuthException)?.message
            ?: "No connection? Sign-in needs internet once — " +
            "after that, KanDong works offline."
    }

    fun submitEmail() {
        error = null; notice = null
        val problem = (if (createMode) AuthValidation.nameError(name)
            else null)
            ?: AuthValidation.emailError(email)
            ?: if (createMode) AuthValidation.passwordError(password)
            else if (password.isEmpty()) "Please enter your password."
            else null
            ?: if (createMode && !consent)
                "Please tick the consent box to create your account."
            else null
        if (problem != null) { error = problem; return }
        busy = true
        scope.launch {
            runCatching {
                if (createMode) FirebaseAuthClient.signUp(
                    context, name, email, password)
                else FirebaseAuthClient.signIn(context, email, password)
            }.onSuccess { busy = false; onSignedIn(it) }
                .onFailure { fail(it) }
        }
    }

    fun submitGoogle() {
        error = null; notice = null
        if (!config.isGoogleConfigured) {
            error = "Google sign-in isn't switched on yet. " +
                "Please use email for now."
            return
        }
        if (!consent) {
            error = "Please tick the consent box to continue."
            return
        }
        busy = true
        scope.launch {
            runCatching {
                val google = GoogleSignIn.requestIdToken(
                    context, config.googleWebClientId)
                FirebaseAuthClient.signInWithGoogleIdToken(
                    context, google.idToken, google.name, google.email)
            }.onSuccess { busy = false; onSignedIn(it) }
                .onFailure { fail(it) }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(th, 40)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("KanDong 看懂", fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold, color = th.ink)
                Text("Point. Read. Understand.", fontSize = 12.sp,
                    color = th.muted)
            }
        }
        Spacer(Modifier.height(16.dp))

        if (!config.isConfigured) {
            Text("Accounts aren't switched on in this build yet. " +
                "Please update KanDong or try again later.",
                fontSize = 14.sp, color = th.danger)
            return@Column
        }

        // Sign in | Create account segmented control.
        Row(Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, th.hairline, RoundedCornerShape(6.dp))) {
            listOf(false to "Sign in", true to "Create account")
                .forEach { (mode, label) ->
                    val sel = createMode == mode
                    Box(Modifier.weight(1f).height(46.dp)
                        .background(if (sel) th.primary else th.card)
                        .clickable(enabled = !busy) {
                            createMode = mode; error = null; notice = null
                        },
                        contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 14.sp, maxLines = 1,
                            softWrap = false,
                            fontWeight = if (sel) FontWeight.SemiBold
                                else FontWeight.Normal,
                            color = if (sel) th.onPrimary else th.muted)
                    }
                }
        }
        Spacer(Modifier.height(12.dp))

        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = th.primary,
            unfocusedBorderColor = th.hairline,
            focusedLabelColor = th.primary,
            unfocusedLabelColor = th.muted,
            focusedTextColor = th.ink, unfocusedTextColor = th.ink,
            cursorColor = th.primary)
        if (createMode) {
            OutlinedTextField(name, { name = it },
                label = { Text("Name") }, singleLine = true,
                enabled = !busy, colors = fieldColors,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(email, { email = it },
            label = { Text("Email") }, singleLine = true,
            enabled = !busy, colors = fieldColors,
            shape = RoundedCornerShape(6.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(password, { password = it },
            label = { Text("Password") }, singleLine = true,
            enabled = !busy, colors = fieldColors,
            shape = RoundedCornerShape(6.dp),
            visualTransformation = if (showPassword)
                VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password),
            trailingIcon = {
                Text(if (showPassword) "Hide" else "Show",
                    fontSize = 12.sp, color = th.primary,
                    modifier = Modifier.clickable {
                        showPassword = !showPassword
                    }.padding(8.dp))
            },
            modifier = Modifier.fillMaxWidth())
        if (createMode) Text("At least 8 characters, letters + numbers.",
            fontSize = 11.sp, color = th.muted,
            modifier = Modifier.padding(top = 4.dp))

        Row(Modifier.fillMaxWidth().padding(top = 8.dp)
            .clickable(enabled = !busy) { consent = !consent },
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(consent, { consent = it }, enabled = !busy,
                colors = CheckboxDefaults.colors(
                    checkedColor = th.primary,
                    checkmarkColor = th.onPrimary,
                    uncheckedColor = th.muted))
            Text("I agree to KanDong storing my name, email and " +
                "account dates so my account can work.",
                fontSize = 12.sp, color = th.ink,
                modifier = Modifier.weight(1f))
        }

        error?.let {
            Text(it, fontSize = 13.sp, color = th.danger,
                modifier = Modifier.padding(top = 8.dp))
        }
        notice?.let {
            Text(it, fontSize = 13.sp, color = th.success,
                modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(12.dp))
        Button(onClick = { submitEmail() }, enabled = !busy,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = th.primary, contentColor = th.onPrimary),
            modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(if (busy) "Please wait…"
                else if (createMode) "Create account" else "Sign in",
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { submitGoogle() }, enabled = !busy,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = th.ink),
            modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("G", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = th.primary)
            Spacer(Modifier.width(8.dp))
            Text("Continue with Google", fontSize = 15.sp,
                maxLines = 1, softWrap = false)
        }
        if (!createMode) {
            TextButton(onClick = {
                error = null; notice = null
                val problem = AuthValidation.emailError(email)
                if (problem != null) { error = problem; return@TextButton }
                busy = true
                scope.launch {
                    runCatching {
                        FirebaseAuthClient.sendPasswordReset(context, email)
                    }.onSuccess {
                        busy = false
                        notice = "Password reset email sent — check your inbox."
                    }.onFailure { fail(it) }
                }
            }, enabled = !busy,
                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Forgot password?", fontSize = 13.sp,
                    color = th.primary, maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Private by design: your scans, history and saved " +
            "words stay on this phone — never uploaded. " +
            "Sign in once, then scanning works offline.",
            fontSize = 11.sp, color = th.muted)
    }
}

/** Account dialog: who is signed in, sign out, delete account. */
@Composable
fun AccountDialog(
    th: Theme, session: AuthSession,
    onDismiss: () -> Unit, onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmingDelete by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val version = remember {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(12.dp),
        containerColor = th.card,
        title = {
            Text("Account", fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold, color = th.ink)
        },
        text = {
            Column {
                Text(session.name.ifBlank { "KanDong user" },
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = th.ink, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(session.email, fontSize = 13.sp, color = th.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Signed in with " +
                    AuthValidation.providerLabel(session.provider) +
                    " · KanDong $version",
                    fontSize = 12.sp, color = th.muted)
                Spacer(Modifier.height(12.dp))
                Text("We store only your name, email and account " +
                    "dates. Scans, history and saved words stay " +
                    "on this phone.",
                    fontSize = 12.sp, color = th.muted)
                if (confirmingDelete) {
                    Spacer(Modifier.height(12.dp))
                    Text("Delete your account for good? Your " +
                        "account details are removed. Words saved " +
                        "on this phone stay on this phone.",
                        fontSize = 13.sp, color = th.danger)
                    if (session.provider == "password") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(password, { password = it },
                            label = { Text("Your password") },
                            singleLine = true, enabled = !busy,
                            visualTransformation =
                                PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 13.sp, color = th.danger)
                }
            }
        },
        confirmButton = {
            if (confirmingDelete) {
                TextButton(onClick = {
                    if (session.provider == "password" &&
                        password.isEmpty()) {
                        error = "Enter your password to delete."
                        return@TextButton
                    }
                    busy = true; error = null
                    scope.launch {
                        runCatching {
                            FirebaseAuthClient.deleteAccount(
                                context, session, password)
                        }.onSuccess { busy = false; onSignedOut() }
                            .onFailure {
                                busy = false
                                error = (it as? AuthException)?.message
                                    ?: "Couldn't delete — check your " +
                                    "connection and try again."
                            }
                    }
                }, enabled = !busy) {
                    Text(if (busy) "Deleting…" else "Delete account",
                        color = th.danger, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = {
                    FirebaseAuthClient.signOut(context); onSignedOut()
                }) {
                    Text("Sign out", color = th.primary,
                        fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            if (confirmingDelete) {
                TextButton(onClick = { confirmingDelete = false },
                    enabled = !busy) {
                    Text("Keep account", color = th.muted)
                }
            } else {
                Row {
                    TextButton(onClick = { confirmingDelete = true }) {
                        Text("Delete account", color = th.danger)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = th.muted)
                    }
                }
            }
        }
    )
}

/** Dismissible "new version" banner (public build, when online). */
@Composable
fun UpdateBanner(
    th: Theme, info: UpdateCheck.UpdateInfo, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().background(th.warm)
        .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("KanDong ${info.versionName} is available",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = th.ink, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (info.notes.isNotBlank())
                Text(info.notes, fontSize = 11.sp, color = th.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("Update", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = th.primary,
            modifier = Modifier.clickable {
                runCatching {
                    context.startActivity(Intent(
                        Intent.ACTION_VIEW, Uri.parse(info.url)))
                }
            }.padding(8.dp))
        Text("✕", fontSize = 14.sp, color = th.muted,
            modifier = Modifier.clickable { onDismiss() }.padding(8.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(th.hairline))
}
