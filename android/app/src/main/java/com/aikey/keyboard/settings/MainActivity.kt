package com.aikey.keyboard.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.aikey.keyboard.auth.AikeyAuthManager
import com.aikey.keyboard.data.AikeyPreferences
import com.aikey.keyboard.data.AikeySettings
import com.aikey.keyboard.data.KeyboardHeight
import com.aikey.keyboard.data.ThemeMode
import com.aikey.keyboard.ime.AikeyInputMethodService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: AikeyPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = AikeyPreferences(applicationContext)

        setContent {
            val settings by preferences.settingsFlow.collectAsState(initial = AikeySettings())
            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            MaterialTheme(
                colorScheme = if (useDarkTheme) darkColorScheme() else lightColorScheme()
            ) {
                AikeyOnboardingAndSettingsScreen(
                    settings = settings,
                    onThemeModeChange = { mode ->
                        lifecycleScopeLaunch { preferences.setThemeMode(mode) }
                    },
                    onKeyboardHeightChange = { height ->
                        lifecycleScopeLaunch { preferences.setKeyboardHeight(height) }
                    },
                    onHapticChange = { enabled ->
                        lifecycleScopeLaunch { preferences.setHapticFeedback(enabled) }
                    },
                    onBackendUrlChange = { url ->
                        lifecycleScopeLaunch { preferences.setBackendUrl(url) }
                    }
                )
            }
        }
    }

    private fun lifecycleScopeLaunch(block: suspend () -> Unit) {
        lifecycleScope.launch { block() }
    }
}

private data class ImeStatus(
    val isEnabled: Boolean,
    val isSelected: Boolean
)

private fun readImeStatus(context: Context): ImeStatus {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    val expectedComponent = ComponentName(context, AikeyInputMethodService::class.java)
    val expectedShortId = expectedComponent.flattenToShortString()
    val expectedFullId = expectedComponent.flattenToString()

    val enabled = imm?.enabledInputMethodList?.any {
        it.packageName == context.packageName &&
            (it.id == expectedShortId || it.id == expectedFullId || it.serviceName == AikeyInputMethodService::class.java.name)
    } ?: false

    val currentDefault = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.DEFAULT_INPUT_METHOD
    )
    val selected = currentDefault == expectedShortId || currentDefault == expectedFullId

    return ImeStatus(isEnabled = enabled, isSelected = selected)
}

@Composable
private fun AikeyOnboardingAndSettingsScreen(
    settings: AikeySettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onKeyboardHeightChange: (KeyboardHeight) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onBackendUrlChange: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val authManager = remember { AikeyAuthManager(context) }

    var imeStatus by remember { mutableStateOf(readImeStatus(context)) }
    var backendUrlInput by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }
    var isFirebaseConfigured by remember { mutableStateOf(authManager.isFirebaseConfigured()) }
    var currentUserEmail by remember { mutableStateOf(authManager.currentUserEmail()) }
    var authEmail by remember { mutableStateOf("") }
    var authPassword by remember { mutableStateOf("") }
    var authStatusMessage by remember { mutableStateOf<String?>(null) }
    var authBusy by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }
    var multilineText by remember { mutableStateOf("") }
    var emailText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }
    var numberText by remember { mutableStateOf("") }
    var phoneText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                imeStatus = readImeStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "AIKEY Keyboard",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enable AIKEY in Android Settings, select it as your active keyboard, and test typing below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OnboardingStepCard(
                stepNumber = 1,
                title = "Enable AIKEY in Keyboard Settings",
                description = "Turn on AIKEY Keyboard in Android's On-screen keyboard settings.",
                completed = imeStatus.isEnabled,
                buttonLabel = if (imeStatus.isEnabled) "Enabled (Open Settings)" else "Open Keyboard Settings",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                }
            )

            OnboardingStepCard(
                stepNumber = 2,
                title = "Select AIKEY as Active Keyboard",
                description = "Open the system keyboard picker and choose AIKEY Keyboard.",
                completed = imeStatus.isSelected,
                buttonLabel = if (imeStatus.isSelected) "Selected (Switch Keyboard)" else "Choose Keyboard",
                enabled = imeStatus.isEnabled,
                onClick = {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                    scope.launch {
                        kotlinx.coroutines.delay(500)
                        imeStatus = readImeStatus(context)
                    }
                }
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "3. Field-Type Test Arena",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Standard Text (Single-line)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                    )
                    OutlinedTextField(
                        value = multilineText,
                        onValueChange = { multilineText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Multiline Notes (Enter inserts newline)") },
                        minLines = 2,
                        maxLines = 4
                    )
                    OutlinedTextField(
                        value = emailText,
                        onValueChange = { emailText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email (adapts @ and .com)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        )
                    )
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Website URL (adapts / and .com)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        )
                    )
                    OutlinedTextField(
                        value = numberText,
                        onValueChange = { numberText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Number / Decimal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        )
                    )
                    OutlinedTextField(
                        value = phoneText,
                        onValueChange = { phoneText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done
                        )
                    )
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = { passwordText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password (sensitive field)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        )
                    )
                    OutlinedButton(
                        onClick = { imeStatus = readImeStatus(context) }
                    ) {
                        Text("Refresh Keyboard Status")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Keyboard Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }

                    Text(
                        text = "Keyboard Height",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardHeight.entries.forEach { height ->
                            FilterChip(
                                selected = settings.keyboardHeight == height,
                                onClick = { onKeyboardHeightChange(height) },
                                label = { Text(height.displayName) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Haptic Keypress Feedback",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Vibrate subtly when tapping keys",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.hapticFeedback,
                            onCheckedChange = onHapticChange
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "AI Backend & Account",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isFirebaseConfigured) {
                            if (currentUserEmail != null) "Signed in: $currentUserEmail"
                            else "Firebase configured • Not signed in"
                        } else {
                            "Firebase not configured (add google-services.json to enable Auth & App Check)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = backendUrlInput,
                        onValueChange = { backendUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("HTTPS Backend URL") },
                        placeholder = { Text("https://api.yourdomain.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val trimmed = backendUrlInput.trim().trimEnd('/')
                            onBackendUrlChange(trimmed)
                            authStatusMessage = if (trimmed.startsWith("https://")) {
                                "Saved URL: $trimmed"
                            } else {
                                "Warning: URL must start with https://"
                            }
                        }) {
                            Text("Save URL")
                        }
                        if (currentUserEmail != null) {
                            OutlinedButton(onClick = {
                                authManager.signOut()
                                currentUserEmail = authManager.currentUserEmail()
                                authStatusMessage = "Signed out."
                            }) {
                                Text("Sign Out")
                            }
                        }
                    }

                    if (isFirebaseConfigured && currentUserEmail == null) {
                        OutlinedTextField(
                            value = authEmail,
                            onValueChange = { authEmail = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                        )
                        OutlinedTextField(
                            value = authPassword,
                            onValueChange = { authPassword = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !authBusy && authEmail.isNotBlank() && authPassword.length >= 6,
                                onClick = {
                                    authBusy = true
                                    authStatusMessage = null
                                    scope.launch {
                                        val res = authManager.signInWithEmail(authEmail, authPassword)
                                        authBusy = false
                                        res.onSuccess {
                                            currentUserEmail = authManager.currentUserEmail()
                                            authStatusMessage = "Signed in."
                                        }.onFailure {
                                            authStatusMessage = it.message ?: "Sign-in failed."
                                        }
                                    }
                                }
                            ) {
                                Text("Sign In")
                            }
                            OutlinedButton(
                                enabled = !authBusy && authEmail.isNotBlank() && authPassword.length >= 6,
                                onClick = {
                                    authBusy = true
                                    authStatusMessage = null
                                    scope.launch {
                                        val res = authManager.registerWithEmail(authEmail, authPassword)
                                        authBusy = false
                                        res.onSuccess {
                                            currentUserEmail = authManager.currentUserEmail()
                                            authStatusMessage = "Account created & signed in."
                                        }.onFailure {
                                            authStatusMessage = it.message ?: "Registration failed."
                                        }
                                    }
                                }
                            ) {
                                Text("Register")
                            }
                        }
                        OutlinedButton(
                            enabled = !authBusy,
                            onClick = {
                                authBusy = true
                                authStatusMessage = null
                                scope.launch {
                                    val res = authManager.signInAnonymously()
                                    authBusy = false
                                    res.onSuccess {
                                        currentUserEmail = authManager.currentUserEmail()
                                        authStatusMessage = "Signed in as guest."
                                    }.onFailure {
                                        authStatusMessage = it.message ?: "Guest sign-in failed."
                                    }
                                }
                            }
                        ) {
                            Text("Continue as Guest (Anonymous)")
                        }
                    }

                    authStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Privacy Guarantee",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "AIKEY never logs ordinary keystrokes, never monitors background text, and disables AI features in password and sensitive input fields. Phase 1 runs 100% locally with no network access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OnboardingStepCard(
    stepNumber: Int,
    title: String,
    description: String,
    completed: Boolean,
    buttonLabel: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$stepNumber. $title",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onClick,
                enabled = enabled
            ) {
                Text(buttonLabel)
            }
        }
    }
}
