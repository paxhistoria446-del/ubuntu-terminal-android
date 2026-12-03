package az.orimind.ubuntuterminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun TerminalApp(vm: TerminalViewModel) {
    val state by vm.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    Scaffold(
        topBar = { Column(Modifier.statusBarsPadding().background(MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ubuntu Terminal", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                Surface(color = Color(0xFF253127), shape = RoundedCornerShape(20.dp)) {
                    Text("LOCAL", color = Color(0xFF8AE234), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Terminal") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Xəta jurnalı (${state.errors.size})") })
            }
        }}
    ) { padding ->
        if (tab == 0) TerminalScreen(state, vm, context, Modifier.padding(padding))
        else ErrorScreen(state, vm, context, Modifier.padding(padding))
    }
}

@Composable
private fun TerminalScreen(state: TerminalState, vm: TerminalViewModel, context: Context, modifier: Modifier) {
    var command by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Android shell · MVP 0.1", color = Color(0xFFAAB2C0), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = vm::clearTerminal) { Text("Təmizlə") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Hazırdır. Nümunə: pwd, ls -la, id, uname -a", color = Color(0xFF8AE234), fontFamily = FontFamily.Monospace) }
            items(state.lines) { line ->
                Column {
                    Text("$ ${line.command}", color = Color(0xFFE95420), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(line.output, color = if (line.exitCode == 0) Color(0xFFD8DEE9) else Color(0xFFFF7B72), fontFamily = FontFamily.Monospace)
                }
            }
        }
        OutlinedTextField(
            value = command, onValueChange = { command = it }, enabled = !state.running,
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (state.running) "İcra olunur…" else "Komanda") },
            leadingIcon = { Text("$", color = Color(0xFF8AE234), fontFamily = FontFamily.Monospace) },
            trailingIcon = { TextButton(enabled = command.isNotBlank() && !state.running, onClick = { vm.execute(command, context.filesDir); command = "" }) { Text("İcra et") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (command.isNotBlank()) { vm.execute(command, context.filesDir); command = "" } })
        )
    }
}

@Composable
private fun ErrorScreen(state: TerminalState, vm: TerminalViewModel, context: Context, modifier: Modifier) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bütün stderr və istisnalar", color = Color(0xFFAAB2C0))
            Spacer(Modifier.weight(1f))
            TextButton(onClick = vm::clearErrors) { Text("Təmizlə") }
        }
        if (state.errors.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Xəta yoxdur", color = Color(0xFF8AE234)) }
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.errors.reversed()) { error ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF251B1B))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Exit ${error.exitCode} · ${formatTime(error.timestamp)}", color = Color(0xFFFFA198), style = MaterialTheme.typography.labelMedium)
                        Text(error.command, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(error.message, color = Color(0xFFFFC1BA), fontFamily = FontFamily.Monospace)
                        TextButton(onClick = { clipboard.setPrimaryClip(ClipData.newPlainText("Terminal xətası", "Komanda: ${error.command}\nExit: ${error.exitCode}\n${error.message}")) }) { Text("Xətanı kopyala") }
                    }
                }
            }
        }
    }
}

private fun formatTime(time: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(time))
