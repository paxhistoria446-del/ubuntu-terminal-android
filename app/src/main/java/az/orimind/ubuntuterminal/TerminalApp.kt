package az.orimind.ubuntuterminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TerminalGreen = Color(0xFF7EE787)
private val TerminalOrange = Color(0xFFFF6B35)
private val TerminalRed = Color(0xFFFF7B72)
private val TerminalMuted = Color(0xFF8B949E)
private val TerminalPanel = Color(0xFF0D1117)
private val UbuntuPurple = Color(0xFF772953)

@Composable
fun TerminalApp(vm: TerminalViewModel) {
    val state by vm.state.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppHeader(
                selectedTab = selectedTab,
                errorCount = state.errors.size,
                state = state,
                onTabSelected = { selectedTab = it },
                onRuntimeSelected = vm::switchRuntime
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).navigationBarsPadding()
        ) {
            if (selectedTab == 0) TerminalScreen(state, vm, context)
            else ErrorScreen(state, vm, context)
        }
    }
}

@Composable
private fun AppHeader(
    selectedTab: Int,
    errorCount: Int,
    state: TerminalState,
    onTabSelected: (Int) -> Unit,
    onRuntimeSelected: (RuntimeMode) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(42.dp), shape = RoundedCornerShape(12.dp), color = TerminalOrange) {
                Box(contentAlignment = Alignment.Center) {
                    Text(">_", color = Color(0xFF160B07), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Ubuntu Terminal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (state.runtimeMode == RuntimeMode.UBUNTU) "Ubuntu 24.04 · PRoot" else "Android local shell · v0.3",
                    color = TerminalMuted,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Spacer(Modifier.weight(1f))
            StatusBadge(state.running, state.ubuntu.phase)
        }
        Spacer(Modifier.height(12.dp))
        RuntimeSelector(state, onRuntimeSelected)
        Spacer(Modifier.height(10.dp))
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.padding(4.dp)) {
                TabPill("Terminal", selectedTab == 0, Modifier.weight(1f)) { onTabSelected(0) }
                TabPill(if (errorCount == 0) "Xəta jurnalı" else "Xəta jurnalı · $errorCount", selectedTab == 1, Modifier.weight(1f)) { onTabSelected(1) }
            }
        }
    }
}

@Composable
private fun StatusBadge(running: Boolean, installPhase: InstallPhase) {
    val installing = installPhase in setOf(InstallPhase.DOWNLOADING, InstallPhase.VERIFYING, InstallPhase.EXTRACTING, InstallPhase.CONFIGURING)
    val label = when { installing -> "QURULUR"; running -> "İŞLƏYİR"; else -> "HAZIR" }
    val color = if (installing || running) Color(0xFFE3B341) else TerminalGreen
    Surface(shape = RoundedCornerShape(50), color = if (installing || running) Color(0xFF342B16) else Color(0xFF15291D), border = BorderStroke(1.dp, color.copy(alpha = .45f))) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(color, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RuntimeSelector(state: TerminalState, onSelected: (RuntimeMode) -> Unit) {
    Surface(color = Color(0xFF11151C), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.fillMaxWidth().padding(4.dp)) {
            RuntimePill("Android shell", state.runtimeMode == RuntimeMode.ANDROID, true, Modifier.weight(1f)) { onSelected(RuntimeMode.ANDROID) }
            RuntimePill(
                if (state.ubuntu.installed) "Ubuntu 24.04" else "Ubuntu · qurulmayıb",
                state.runtimeMode == RuntimeMode.UBUNTU,
                state.ubuntu.installed,
                Modifier.weight(1f)
            ) { onSelected(RuntimeMode.UBUNTU) }
        }
    }
}

@Composable
private fun RuntimePill(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        color = if (selected) if (text.startsWith("Ubuntu")) UbuntuPurple else Color(0xFF243042) else Color.Transparent,
        shape = RoundedCornerShape(9.dp)
    ) {
        Text(text, Modifier.padding(vertical = 8.dp).fillMaxWidth(), color = if (enabled) Color.White else TerminalMuted, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

@Composable
private fun TabPill(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.clickable(onClick = onClick), color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent, shape = RoundedCornerShape(10.dp)) {
        Text(text, Modifier.padding(vertical = 10.dp).fillMaxWidth(), color = if (selected) Color.White else TerminalMuted, textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TerminalScreen(state: TerminalState, vm: TerminalViewModel, context: Context) {
    var command by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val lastEntry = state.entries.lastOrNull()

    LaunchedEffect(state.entries.size, lastEntry?.combinedOutput) {
        if (state.entries.isNotEmpty()) listState.animateScrollToItem(state.entries.size)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp).imePadding()) {
        if (!state.ubuntu.installed || state.ubuntu.phase == InstallPhase.FAILED) {
            UbuntuInstallCard(state.ubuntu, vm::installUbuntu, vm::cancelUbuntuInstall)
            Spacer(Modifier.height(10.dp))
        } else if (state.runtimeMode == RuntimeMode.UBUNTU) {
            UbuntuReadyStrip(vm::resetUbuntu)
            Spacer(Modifier.height(10.dp))
        }
        Surface(
            Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            color = TerminalPanel, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column {
                TerminalToolbar(compactPath(state.workingDirectory, context, state.runtimeMode), state.running, vm::clearTerminal, vm::stopCommand)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Column(Modifier.padding(top = 14.dp)) {
                            Text(
                                if (state.runtimeMode == RuntimeMode.UBUNTU) "Ubuntu 24.04.5 LTS · PRoot" else "Android Terminal v0.3",
                                color = TerminalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (state.runtimeMode == RuntimeMode.UBUNTU) "apt, bash və Ubuntu paketləri hazırdır. systemd və Docker dəstəklənmir."
                                else "Android shell hazırdır. Ubuntu-nu yuxarıdakı kartdan quraşdıra bilərsən.",
                                color = TerminalMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp
                            )
                        }
                    }
                    items(state.entries, key = { it.id }) { TerminalEntryView(it, context) }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        CommandInput(
            value = command,
            running = state.running,
            onValueChange = { command = it },
            onPrevious = { command = vm.previousCommand() },
            onNext = { command = vm.nextCommand() },
            onSubmit = { if (command.isNotBlank()) { vm.execute(command); command = "" } }
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun UbuntuInstallCard(ubuntu: UbuntuInstallState, onInstall: () -> Unit, onCancel: () -> Unit) {
    val installing = ubuntu.phase in setOf(InstallPhase.DOWNLOADING, InstallPhase.VERIFYING, InstallPhase.EXTRACTING, InstallPhase.CONFIGURING)
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF21141C)), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Color(0xFF5B3149))) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(38.dp), shape = RoundedCornerShape(11.dp), color = UbuntuPurple) {
                    Box(contentAlignment = Alignment.Center) { Text("U", color = Color.White, fontWeight = FontWeight.Black) }
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ubuntu 24.04.5 LTS", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(ubuntu.detail.ifBlank { "Rootfs ilk açılışda endiriləcək" }, color = Color(0xFFC8AFC0), fontSize = 12.sp)
                }
                if (installing) TextButton(onClick = onCancel) { Text("Dayandır", color = TerminalRed) }
                else Button(onClick = onInstall, enabled = ubuntu.supported, colors = ButtonDefaults.buttonColors(containerColor = TerminalOrange)) { Text(if (ubuntu.phase == InstallPhase.FAILED) "Yenidən" else "Quraşdır") }
            }
            Spacer(Modifier.height(10.dp))
            if (installing) {
                if (ubuntu.progress != null) LinearProgressIndicator(progress = { ubuntu.progress }, modifier = Modifier.fillMaxWidth(), color = TerminalOrange, trackColor = Color(0xFF4B303D))
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = TerminalOrange, trackColor = Color(0xFF4B303D))
                Spacer(Modifier.height(7.dp))
                Text(progressText(ubuntu), color = Color(0xFFC8AFC0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            } else {
                Text(
                    if (ubuntu.supported) "Təxminən 30 MB endirmə, açıldıqdan sonra 100–200+ MB. Wi-Fi tövsiyə olunur."
                    else "Bu cihaz dəstəklənmir. Hazırkı build arm64-v8a üçündür.",
                    color = TerminalMuted, fontSize = 11.sp, lineHeight = 16.sp
                )
            }
            if (ubuntu.phase == InstallPhase.FAILED) {
                Spacer(Modifier.height(7.dp))
                Text(ubuntu.error?.lineSequence()?.firstOrNull() ?: "Naməlum quraşdırma xətası", color = TerminalRed, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun UbuntuReadyStrip(onReset: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFF15291D), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF2D6A3D))) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✓", color = TerminalGreen, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("Ubuntu hazırdır", color = TerminalGreen, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onReset) { Text("Ubuntu-nu sil", color = TerminalMuted, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun TerminalToolbar(path: String, running: Boolean, onClear: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(9.dp).background(Color(0xFFFF5F56), CircleShape))
            Box(Modifier.size(9.dp).background(Color(0xFFFFBD2E), CircleShape))
            Box(Modifier.size(9.dp).background(Color(0xFF27C93F), CircleShape))
        }
        Spacer(Modifier.width(12.dp))
        Text(path, Modifier.weight(1f), color = TerminalMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (running) TextButton(onClick = onStop, colors = ButtonDefaults.textButtonColors(contentColor = TerminalRed)) { Text("Dayandır", fontWeight = FontWeight.Bold) }
        else TextButton(onClick = onClear) { Text("Təmizlə") }
    }
}

@Composable
private fun TerminalEntryView(entry: TerminalEntry, context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Text("$ ", color = TerminalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Text(entry.command, Modifier.weight(1f), color = Color(0xFFF0F3F6), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            val code = entry.exitCode
            if (code == null) CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.5.dp, color = TerminalOrange)
            else Text("$code", color = if (code == 0) TerminalGreen else TerminalRed, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
        AnimatedVisibility(entry.output.isNotBlank()) {
            Text(
                entry.output,
                Modifier.fillMaxWidth().padding(top = 5.dp).clickable {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Terminal çıxışı", entry.output))
                    Toast.makeText(context, "Çıxış kopyalandı", Toast.LENGTH_SHORT).show()
                },
                color = if ((entry.exitCode ?: 0) == 0 && entry.stderr.isBlank()) Color(0xFFCAD1D9) else TerminalRed,
                fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun CommandInput(value: String, running: Boolean, onValueChange: (String) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onSubmit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Row {
                TextButton(onClick = onPrevious, modifier = Modifier.width(42.dp)) { Text("↑", fontSize = 18.sp) }
                TextButton(onClick = onNext, modifier = Modifier.width(42.dp)) { Text("↓", fontSize = 18.sp) }
            }
        }
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = value, onValueChange = onValueChange, modifier = Modifier.weight(1f), singleLine = true,
            placeholder = { Text(if (running) "stdin göndər…" else "Komanda yaz…", color = TerminalMuted) },
            leadingIcon = { Text(if (running) ">" else "$", color = if (running) TerminalOrange else TerminalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedBorderColor = TerminalOrange, unfocusedBorderColor = MaterialTheme.colorScheme.outline, cursorColor = TerminalOrange),
            shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSubmit() })
        )
        Spacer(Modifier.width(8.dp))
        Button(onClick = onSubmit, enabled = value.isNotBlank(), modifier = Modifier.height(56.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = TerminalOrange)) {
            Text(if (running) "Göndər" else "İcra", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ErrorScreen(state: TerminalState, vm: TerminalViewModel, context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Diaqnostika", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Komanda, PRoot, quraşdırma və tətbiq xətaları saxlanılır", color = TerminalMuted, style = MaterialTheme.typography.bodySmall)
            }
            if (state.errors.isNotEmpty()) {
                OutlinedButton(onClick = {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Xəta jurnalı", state.errors.joinToString("\n\n") { errorText(it) }))
                    Toast.makeText(context, "Bütün xətalar kopyalandı", Toast.LENGTH_SHORT).show()
                }) { Text("Hamısını kopyala") }
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = vm::clearErrors) { Text("Sil", color = TerminalRed) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (state.errors.isEmpty()) {
            Surface(Modifier.fillMaxSize(), color = TerminalPanel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(shape = CircleShape, color = Color(0xFF15291D)) { Text("✓", Modifier.padding(16.dp), color = TerminalGreen, fontSize = 26.sp) }
                        Spacer(Modifier.height(12.dp))
                        Text("Xəta yoxdur", fontWeight = FontWeight.Bold)
                        Text("Yeni xətalar burada görünəcək", color = TerminalMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.errors.asReversed(), key = { it.id }) { error ->
                    ErrorCard(error) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal xətası", errorText(error)))
                        Toast.makeText(context, "Xəta kopyalandı", Toast.LENGTH_SHORT).show()
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun ErrorCard(error: ErrorEntry, onCopy: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF171216)), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFF4A2528))) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFF3B1D21), shape = RoundedCornerShape(7.dp)) {
                    Text(if (error.type == "COMMAND") "EXIT ${error.exitCode}" else error.type, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = TerminalRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Text(formatTime(error.timestamp), color = TerminalMuted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onCopy) { Text("Kopyala") }
            }
            Text(error.command, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(7.dp))
            Text(error.message, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), color = Color(0xFFFFB4AB), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

private fun compactPath(path: String, context: Context, mode: RuntimeMode): String {
    if (mode == RuntimeMode.UBUNTU) return if (path.startsWith("/root")) "~" + path.removePrefix("/root") else path
    val home = context.filesDir.absolutePath
    return if (path.startsWith(home)) "~" + path.removePrefix(home) else path
}

private fun progressText(state: UbuntuInstallState): String {
    val percent = state.progress?.let { " · ${(it * 100).toInt()}%" }.orEmpty()
    val bytes = if (state.totalBytes > 0) " · ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}" else ""
    return "${state.detail}$percent$bytes"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(Locale.US, bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(Locale.US, bytes / 1024.0)
    else -> "$bytes B"
}

private fun errorText(error: ErrorEntry): String =
    "Növ: ${error.type}\nTarix: ${formatTime(error.timestamp)}\nKomanda: ${error.command}\nExit: ${error.exitCode}\n${error.message}"

private fun formatTime(time: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(time))
