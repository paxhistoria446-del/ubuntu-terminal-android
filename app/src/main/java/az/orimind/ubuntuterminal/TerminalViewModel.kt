package az.orimind.ubuntuterminal

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class TerminalViewModel : ViewModel() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TerminalState())
    val state = _state.asStateFlow()

    fun execute(command: String, workingDirectory: File) {
        val clean = command.trim()
        if (clean.isEmpty() || _state.value.running) return
        _state.update { it.copy(running = true) }
        scope.launch {
            try {
                val process = ProcessBuilder("/system/bin/sh", "-c", clean)
                    .directory(workingDirectory)
                    .redirectErrorStream(false)
                    .start()
                val stdout = process.inputStream.bufferedReader().use { it.readText() }
                val stderr = process.errorStream.bufferedReader().use { it.readText() }
                val code = process.waitFor()
                val output = listOf(stdout.trimEnd(), stderr.trimEnd()).filter { it.isNotBlank() }.joinToString("\n")
                val line = TerminalLine(clean, output.ifBlank { "(çıxış yoxdur)" }, code)
                _state.update { current ->
                    val error = if (code != 0 || stderr.isNotBlank()) ErrorEntry(clean, stderr.ifBlank { "Komanda $code kodu ilə bitdi" }, code) else null
                    current.copy(lines = current.lines + line, errors = error?.let { current.errors + it } ?: current.errors, running = false)
                }
            } catch (t: Throwable) {
                val message = t.stackTraceToString()
                _state.update { it.copy(
                    lines = it.lines + TerminalLine(clean, message, -1),
                    errors = it.errors + ErrorEntry(clean, message, -1),
                    running = false
                ) }
            }
        }
    }

    fun clearTerminal() = _state.update { it.copy(lines = emptyList()) }
    fun clearErrors() = _state.update { it.copy(errors = emptyList()) }
    override fun onCleared() { scope.cancel() }
}
