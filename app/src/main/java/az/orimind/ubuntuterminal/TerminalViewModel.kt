package az.orimind.ubuntuterminal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private val ubuntuRuntime = UbuntuRuntime(application)
    private val idGenerator = AtomicLong(System.currentTimeMillis())
    private val androidHome = application.filesDir.canonicalFile

    private val _state = MutableStateFlow(
        TerminalState(
            errors = errorStore.load(),
            workingDirectory = if (ubuntuRuntime.installed) "/root" else androidHome.absolutePath,
            runtimeMode = if (ubuntuRuntime.installed) RuntimeMode.UBUNTU else RuntimeMode.ANDROID,
            ubuntu = ubuntuRuntime.state()
        )
    )
    val state = _state.asStateFlow()

    @Volatile private var activeProcess: Process? = null
    @Volatile private var activeScript: File? = null
    private var installJob: Job? = null
    private var historyPosition = 0

    fun installUbuntu() {
        if (installJob?.isActive == true || _state.value.running) return
        installJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                ubuntuRuntime.install { installState ->
                    _state.update { it.copy(ubuntu = installState, sessionMessage = installState.detail) }
                }
                _state.update {
                    it.copy(
                        runtimeMode = RuntimeMode.UBUNTU,
                        workingDirectory = "/root",
                        ubuntu = ubuntuRuntime.state(),
                        sessionMessage = "Ubuntu və əsas alətlər hazırdır"
                    )
                }
                addSystemEntry("Ubuntu 24.04.5 LTS hazırdır. curl, Python, pip, Git və OpenSSH quraşdırılıb.")
            } catch (throwable: Throwable) {
                if (throwable is kotlinx.coroutines.CancellationException) {
                    _state.update {
                        it.copy(ubuntu = ubuntuRuntime.state(), sessionMessage = "Quraşdırma dayandırıldı")
                    }
                } else {
                    addError(
                        ErrorEntry(
                            command = "Ubuntu quraşdırılması",
                            message = throwable.stackTraceToString(),
                            exitCode = -1,
                            type = "INSTALL"
                        )
                    )
                }
            }
        }
    }

    fun cancelUbuntuInstall() {
        installJob?.cancel()
        installJob = null
    }

    fun switchRuntime(mode: RuntimeMode) {
        if (_state.value.running || installJob?.isActive == true) return
        if (mode == RuntimeMode.UBUNTU && !ubuntuRuntime.installed) return
        _state.update {
            it.copy(
                runtimeMode = mode,
                workingDirectory = if (mode == RuntimeMode.UBUNTU) "/root" else androidHome.absolutePath,
                sessionMessage = if (mode == RuntimeMode.UBUNTU) "Ubuntu hazırdır" else "Android shell hazırdır"
            )
        }
    }

    fun resetUbuntu() {
        if (_state.value.running || installJob?.isActive == true) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ubuntuRuntime.reset() }
                .onSuccess {
                    _state.update {
                        it.copy(
                            runtimeMode = RuntimeMode.ANDROID,
                            workingDirectory = androidHome.absolutePath,
                            ubuntu = ubuntuRuntime.state(),
                            sessionMessage = "Ubuntu silindi"
                        )
                    }
                }
                .onFailure {
                    addError(ErrorEntry(command = "Ubuntu-nu sil", message = it.stackTraceToString(), exitCode = -1, type = "INSTALL"))
                }
        }
    }

    fun execute(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return
        if (_state.value.running) {
            sendInput(command)
            return
        }
        if (looksLikeShellDiagnostic(command)) {
            addSystemEntry("Bu mətn shell xəta çıxışıdır, icra edilə bilən komanda deyil. Yalnız prompt-dan sonra yazdığın komandanı daxil et.")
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

        var mode = _state.value.runtimeMode
        if (mode == RuntimeMode.ANDROID && ubuntuRuntime.installed && isUbuntuCommand(command)) {
            mode = RuntimeMode.UBUNTU
            _state.update {
                it.copy(
                    runtimeMode = RuntimeMode.UBUNTU,
                    workingDirectory = "/root",
                    sessionMessage = "Komanda Ubuntu rejiminə yönləndirildi"
                )
            }
        }
        if (mode == RuntimeMode.UBUNTU && !ubuntuRuntime.installed) {
            addSystemEntry("Ubuntu tam quraşdırılmayıb. Quraşdırma kartında 'Tamamla' düyməsini bas.", isError = true)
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
                val processBuilder = if (mode == RuntimeMode.UBUNTU) {
                    ubuntuRuntime.processBuilder(
                        guestArgv = listOf("/bin/bash", "-lc", "set -o pipefail\n$command"),
                        workingDirectory = _state.value.workingDirectory
                    )
                } else {
                    val commandDirectory = File(app.cacheDir, "commands").apply { mkdirs() }
                    script = File(commandDirectory, "command-$id.sh").apply {
                        writeText("#!/system/bin/sh\n$command\n")
                    }
                    activeScript = script
                    ProcessBuilder("/system/bin/sh", script.absolutePath)
                        .directory(androidDirectory())
                        .apply {
                            environment()["HOME"] = app.filesDir.absolutePath
                            environment()["TMPDIR"] = app.cacheDir.absolutePath
                        }
                }

                val process = processBuilder.redirectErrorStream(false).start()
                activeProcess = process
                val stdoutJob = launch { readStream(id, process.inputStream, isError = false) }
                val stderrJob = launch { readStream(id, process.errorStream, isError = true) }
                val exitCode = process.waitFor()
                joinAll(stdoutJob, stderrJob)
                finishCommand(id, command, exitCode)
            } catch (throwable: Throwable) {
                appendOutput(id, throwable.stackTraceToString(), isError = true)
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
                process.outputStream.bufferedWriter().apply { write(input); newLine(); flush() }
                appendOutput(id, "\n› $input\n", isError = false)
            }.onFailure { appendOutput(id, "\n${it.message ?: "stdin göndərilmədi"}\n", isError = true) }
        }
    }

    fun stopCommand() {
        activeProcess?.let { process ->
            runCatching { process.destroy() }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { Thread.sleep(350); if (process.isAlive) process.destroyForcibly() }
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
        val id = idGenerator.incrementAndGet()
        val mode = _state.value.runtimeMode
        val resolvedPath: String
        val valid: Boolean

        if (mode == RuntimeMode.UBUNTU) {
            val target = normalizeGuestPath(
                when (rawTarget) {
                    "", "~", "\$HOME" -> "/root"
                    else -> if (rawTarget.startsWith('/')) rawTarget else "${_state.value.workingDirectory}/$rawTarget"
                }
            )
            resolvedPath = target
            valid = ubuntuRuntime.hostPath(target).isDirectory
        } else {
            val current = androidDirectory()
            val target = when (rawTarget) {
                "", "~", "\$HOME" -> androidHome
                else -> File(rawTarget).let { if (it.isAbsolute) it else File(current, rawTarget) }
            }
            val resolved = runCatching { target.canonicalFile }.getOrDefault(target)
            resolvedPath = resolved.absolutePath
            valid = resolved.isDirectory
        }

        if (valid) {
            _state.update { current ->
                current.copy(
                    workingDirectory = resolvedPath,
                    entries = current.entries + TerminalEntry(
                        id = id, command = command, stdout = resolvedPath,
                        combinedOutput = resolvedPath, exitCode = 0
                    )
                )
            }
        } else {
            val message = "cd: $resolvedPath: qovluq tapılmadı"
            addError(ErrorEntry(command = command, message = message, exitCode = 1))
            _state.update { current ->
                current.copy(entries = current.entries + TerminalEntry(
                    id = id, command = command, stderr = message,
                    combinedOutput = message, exitCode = 1
                ))
            }
        }
    }

    private fun normalizeGuestPath(path: String): String {
        val parts = arrayListOf<String>()
        path.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return "/" + parts.joinToString("/")
    }

    private fun androidDirectory(): File = File(_state.value.workingDirectory)
        .takeIf { it.isDirectory } ?: androidHome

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
                else if (isError) entry.copy(stderr = entry.stderr + text, combinedOutput = entry.combinedOutput + text)
                else entry.copy(stdout = entry.stdout + text, combinedOutput = entry.combinedOutput + text)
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
        // stderr can contain warnings and progress from successful tools. It is
        // an error only when the process itself reports a non-zero exit code.
        if (exitCode != 0) {
            val message = entry.stderr.trim().ifBlank {
                entry.stdout.trim().ifBlank { "Komanda $exitCode kodu ilə dayandı" }
            }
            addError(ErrorEntry(command = command, message = message, exitCode = exitCode))
        }
    }

    private fun isUbuntuCommand(command: String): Boolean {
        val first = command.substringBefore(' ').substringAfterLast('/').lowercase()
        return first in setOf(
            "apt", "apt-get", "dpkg", "pip", "pip3", "python", "python3",
            "curl", "wget", "git", "ssh", "bash", "opencode"
        ) || command.contains("| bash") || command.contains("| sh")
    }

    private fun looksLikeShellDiagnostic(command: String): Boolean {
        val text = command.trimStart()
        return text.startsWith("/bin/bash:") || text.startsWith("bash:") ||
            text.startsWith("/bin/sh:") || text.startsWith("sh:") ||
            text.startsWith("proot info:") || text.startsWith("*** stack smashing detected ***")
    }

    private fun addSystemEntry(message: String, isError: Boolean = false) {
        val id = idGenerator.incrementAndGet()
        _state.update { current ->
            current.copy(entries = current.entries + TerminalEntry(
                id = id,
                command = if (isError) "sistem xətası" else "sistem",
                stdout = if (isError) "" else message,
                stderr = if (isError) message else "",
                combinedOutput = message,
                exitCode = if (isError) 1 else 0
            ))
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
        installJob?.cancel()
        activeProcess?.destroyForcibly()
        activeScript?.delete()
        super.onCleared()
    }
}
