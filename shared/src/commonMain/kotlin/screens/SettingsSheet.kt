package com.karrarabdali.languages.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.karrarabdali.languages.data.*
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.VoiceChoice
import com.russhwolf.settings.Settings

/// The learner's settings: the language for translations, the voice, and (while we build) the server.
@Composable
fun SettingsSheet(onClose: () -> Unit) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val settings = remember { Settings() }
    var confirmReset by remember { mutableStateOf(false) }
    var sayNumbers by remember { mutableStateOf(settings.getBoolean(SayNumbers.key, true)) }
    var narrator by remember { mutableStateOf(settings.getString(VoiceChoice.key, "")) }
    var server by remember { mutableStateOf(false) }
    val recordings = Speaker.recordings

    /// The chosen voice, with no choice yet meaning the default narrator.
    val voice = when {
        narrator == VoiceChoice.system || recordings.narrators.isEmpty() -> VoiceChoice.system
        recordings.narrators.any { it.id == narrator } -> narrator
        else -> recordings.standard
    }
    fun chooseVoice(id: String) {
        narrator = id
        settings.putString(VoiceChoice.key, id)
        Speaker.stop()
    }

    Sheet(T("Settings"), onClose, confirm = T("Done") to onClose) {
        FormSection(T("Translations in")) {
            for (lang in store.readyLanguages) {
                // "Українська · Ukrainian", but English only once
                CheckRow(if (lang.native == lang.name) lang.name else "${lang.native} · ${lang.name}", store.lang == lang.code) {
                    store.lang = lang.code
                }
            }
        }
        FormSection(
            T("Voice"),
            footer = if (recordings.narrators.isEmpty() || voice == VoiceChoice.system)
                T("For a clearer system voice on Android: Settings > System > Languages > Text-to-speech output, and install a {lang} voice.")
            else T("Recorded lines play in this voice. Lines not recorded yet use the phone's own {lang} voice."),
        ) {
            if (recordings.narrators.isEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Icon(symbol("waveform"), null, tint = Theme.accent)
                    Text(T("Recorded voices are on the way. Until then the app uses the phone's own {lang} voice."), style = Type.callout, color = Theme.ink)
                }
            } else {
                for (n in recordings.narrators) CheckRow(n.name, voice == n.id) { chooseVoice(n.id) }
                CheckRow(T("System voice"), voice == VoiceChoice.system) { chooseVoice(VoiceChoice.system) }
            }
        }
        FormSection(footer = T("In a picture scene, the voice says each word's number first.")) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Switch) {
                    sayNumbers = !sayNumbers
                    settings.putBoolean(SayNumbers.key, sayNumbers)
                }.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(T("Say the numbers"), style = Type.body, color = Theme.ink, modifier = Modifier.weight(1f))
                Switch(
                    checked = sayNumbers,
                    onCheckedChange = { sayNumbers = it; settings.putBoolean(SayNumbers.key, it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = Theme.accent),
                )
            }
        }
        FormSection {
            Text(
                T("Reset my progress"), style = Type.body, color = Theme.bad,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { confirmReset = true }.padding(16.dp),
            )
        }
        // The server part is for building the app only, so it stays in English.
        FormSection(footer = "Only while we build the app: where it reads the course from.") {
            Text(
                "Server address", style = Type.body, color = Theme.accent,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { server = true }.padding(16.dp),
            )
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(T("Reset all progress?")) },
            text = { Text(T("Every heard word, finished lesson and exam score on this phone is cleared.")) },
            confirmButton = { TextButton({ progress.reset(); confirmReset = false }) { Text(T("Reset"), color = Theme.bad) } },
            dismissButton = { TextButton({ confirmReset = false }) { Text(T("Cancel"), color = Theme.ink) } },
            containerColor = Theme.card,
        )
    }
    if (server) ServerSheet { server = false }
}

/// Where the app reads the course from while we build. Not for learners: it goes before release.
@Composable
fun ServerSheet(onClose: () -> Unit) {
    val store = LocalCourseStore.current
    var address by remember { mutableStateOf(Server.root) }
    Sheet(
        "Server", onClose, cancel = "Cancel",
        confirm = "Save" to {
            val trimmed = address.trim()
            val settings = Settings()
            if (trimmed == Platform.standardServer || trimmed.isEmpty()) settings.remove(Server.key) else settings.putString(Server.key, trimmed)
            onClose()
            store.reload()
        },
    ) {
        FormSection(
            "Server address",
            footer = "The Mac shares the course on your home Wi-Fi. In the website folder, run:\npython3 tools/serve-phone.py\n" +
                "It prints the address to type here. The Android emulator can use http://10.0.2.2:8765/.",
        ) {
            OutlinedTextField(
                address, { address = it },
                placeholder = { Text("http://192.168.1.20:8765/") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Theme.ink, unfocusedTextColor = Theme.ink, focusedBorderColor = Theme.accent),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
        }
        FormSection {
            Text(
                "Use the standard address", style = Type.body, color = Theme.accent,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { address = Platform.standardServer }.padding(16.dp),
            )
        }
    }
}

/// A full-screen sheet with a title bar: Cancel on the left, the confirming action on the right.
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    cancel: String? = null,
    confirm: Pair<String, () -> Unit>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Theme.paper).safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
                if (cancel != null) TextButton(onClose, Modifier.align(Alignment.CenterStart)) { Text(cancel, color = Theme.accent, fontSize = 17.sp) }
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.align(Alignment.Center))
                if (confirm != null) {
                    TextButton(confirm.second, Modifier.align(Alignment.CenterEnd)) {
                        Text(confirm.first, color = Theme.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
                    .widthIn(max = 640.dp).align(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) { content() }
        }
    }
}

/// A group of rows on a card, with a small heading over it and a note under it (a Form Section).
@Composable
fun FormSection(header: String? = null, footer: String? = null, rows: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (header != null) Text(header.uppercase(), style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.padding(horizontal = 16.dp))
        Column(Modifier.fillMaxWidth().background(Theme.card, RoundedCornerShape(12.dp))) { rows() }
        if (footer != null) Text(footer, style = Type.footnote, color = Theme.inkSoft, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/// A row to pick, with a tick when it is picked.
@Composable
fun CheckRow(text: String, picked: Boolean, onPick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onPick).semantics { selected = picked }.padding(16.dp),
    ) {
        Text(text, style = Type.body, color = Theme.ink, modifier = Modifier.weight(1f))
        if (picked) Icon(symbol("checkmark"), null, tint = Theme.accent, modifier = Modifier.size(20.dp))
    }
}

