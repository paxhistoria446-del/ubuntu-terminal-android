package az.orimind.ubuntuterminal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val errorStore = ErrorLogStore(application)
    private val idGenerator = AtomicLong(System.currentTimeMillis())
    private val initialDirectory = application.filesDir.canonicalFile

    private val _state = MutableStateFlow(
        TerminalState(
            errors = errorStore.load(),
            workingDirectory = initialDirectory.absolutePath
        )
    )
    val state = _state.asStateFlow()

    @Volatile private var activeProcess: Process? = null
    @Volatile private var activeScript: File? = null
    private var historyPosition = 0

    fun execute(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return
        if (_state.value.running) {
            sendInput(command)
            return
        }

        if (command == "clear") {
            clearTerminal()
            rememberCommand(command)
            return
        }
        if (command == "cd" || command.startsWith("cd ")) {
            changeDirectory(command)
            rememberCommand(command)
            return
        }

        val id = idGenerator.incrementAndGet()
        rememberCommand(command)
        _state.update { current ->
            current.copy(
                entries = current.entries + TerminalEntry(id = id, command = command),
                running = true,
                activeCommandId = id,
                sessionMessage = "İcra olunur"
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            var script: File? = null
            try {
                val commandDirectory = File(app.cacheDir, "commands").apply { mkdirs() }
                script = File(commandDirectory, "command-$id.sh").apply {
                    writeText("#!/system/bin/sh\n$command\n")
                }
                activeScript = script

                val directory = File(_state.value.workingDirectory).takeIf { it.isDirectory }
                    ?: initialDirectory
                val process = ProcessBuilder("/system/bin/sh", script.absolutePath)
                    .directory(directory)
                    .redirectErrorStream(false)
                    .apply {
                        environment()["HOME"] = app.filesDir.absolutePath
                        environment()["TMPDIR"] = app.cacheDir.absolutePath
                    }
                    .start()
                activeProcess = process

                val stdoutJob = launch { readStream(id, process.inputStream, isError = false) }
                val stderrJob = launch { readStream(id, process.errorStream, isError = true) }
                val exitCode = process.waitFor()
                joinAll(stdoutJob, stderrJob)
                finishCommand(id, command, exitCode)
            } catch (throwable: Throwable) {
                val message = throwable.stackTraceToString()
                appendOutput(id, message, isError = true)
                finishCommand(id, command, -1)
            } finally {
                activeProcess = null
                activeScript = null
                script?.delete()
            }
        }
    }

    fun sendInput(input: String) {
        val process = activeProcess ?: return
        val id = _state.value.activeCommandId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                process.outputStream.bufferedWriter().apply {
                    write(input)
                    newLine()
                    flush()
                }
                appendOutput(id, "\n› $input\n", isError = false)
            }.onFailure { throwable ->
                appendOutput(id, "\n${throwable.message ?: "stdin göndərilmədi"}\n", isError = true)
            }
        }
    }

    fun stopCommand() {
        activeProcess?.let { process ->
            runCatching { process.destroy() }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    Thread.sleep(350)
                    if (process.isAlive) process.destroyForcibly()
                }
            }
        }
    }

    fun previousCommand(): String {
        val history = _state.value.history
        if (history.isEmpty()) return ""
        historyPosition = (historyPosition - 1).coerceAtLeast(0)
        return history[historyPosition]
    }

    fun nextCommand(): String {
        val history = _state.value.history
        if (history.isEmpty()) return ""
        historyPosition = (historyPosition + 1).coerceAtMost(history.size)
        return if (historyPosition == history.size) "" else history[historyPosition]
    }

    fun clearTerminal() = _state.update { it.copy(entries = emptyList()) }

    fun clearErrors() {
        errorStore.save(emptyList())
        _state.update { it.copy(errors = emptyList()) }
    }

    private fun rememberCommand(command: String) {
        _state.update { current ->
            val updated = (current.history + command).takeLast(100)
            historyPosition = updated.size
            current.copy(history = updated)
        }
    }

    private fun changeDirectory(command: String) {
        val rawTarget = command.removePrefix("cd").trim().trim('"', '\'')
        val currentDirectory = File(_state.value.workingDirectory)
        val target = when (rawTarget) {
            "", "~", "\$HOME" -> initialDirectory
            else -> File(rawTarget).let { if (it.isAbsolute) it else File(currentDirectory, rawTarget) }
        }
        val resolved = runCatching { target.canonicalFile }.getOrDefault(target)
        val id = idGenerator.incrementAndGet()
        if (resolved.isDirectory) {
            _state.update { current ->
                current.copy(
                    workingDirectory = resolved.absolutePath,
                    entries = current.entries + TerminalEntry(
                        id = id,
                        command = command,
                        stdout = resolved.absolutePath,
                        combinedOutput = resolved.absolutePath,
                        exitCode = 0
                    )
                )
            }
        } else {
            val message = "cd: ${target.path}: qovluq tapılmadı"
            val error = ErrorEntry(command = command, message = message, exitCode = 1)
            addError(error)
            _state.update { current ->
                current.copy(
                    entries = current.entries + TerminalEntry(
                        id = id,
                        command = command,
                        stderr = message,
                        combinedOutput = message,
                        exitCode = 1
                    )
                )
            }
        }
    }

    private fun readStream(id: Long, stream: InputStream, isError: Boolean) {
        stream.bufferedReader().use { reader ->
            val buffer = CharArray(512)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                appendOutput(id, String(buffer, 0, count), isError)
            }
        }
    }

    private fun appendOutput(id: Long, text: String, isError: Boolean) {
        _state.update { current ->
            current.copy(entries = current.entries.map { entry ->
                if (entry.id != id) entry
                else if (isError) entry.copy(
                    stderr = entry.stderr + text,
                    combinedOutput = entry.combinedOutput + text
                ) else entry.copy(
                    stdout = entry.stdout + text,
                    combinedOutput = entry.combinedOutput + text
                )
            })
        }
    }

    private fun finishCommand(id: Long, command: String, exitCode: Int) {
        var finalEntry: TerminalEntry? = null
        _state.update { current ->
            val entries = current.entries.map { entry ->
                if (entry.id == id) entry.copy(exitCode = exitCode).also { finalEntry = it } else entry
            }
            current.copy(
                entries = entries,
                running = false,
                activeCommandId = null,
                sessionMessage = if (exitCode == 0) "Hazırdır" else "Exit $exitCode"
            )
        }
        val entry = finalEntry ?: return
        if (exitCode != 0 || entry.stderr.isNotBlank()) {
            val message = entry.stderr.trim().ifBlank {
                entry.stdout.trim().ifBlank { "Komanda $exitCode kodu ilə dayandı" }
            }
            addError(ErrorEntry(command = command, message = message, exitCode = exitCode))
        }
    }

    private fun addError(error: ErrorEntry) {
        _state.update { current ->
            val updated = (current.errors + error).takeLast(200)
            errorStore.save(updated)
            current.copy(errors = updated)
        }
    }

    override fun onCleared() {
        activeProcess?.destroyForcibly()
        activeScript?.delete()
        super.onCleared()
    }
}
