package az.orimind.ubuntuterminal

enum class RuntimeMode { ANDROID, UBUNTU }

enum class InstallPhase {
    NOT_INSTALLED, DOWNLOADING, VERIFYING, EXTRACTING, CONFIGURING, READY, FAILED
}

data class UbuntuInstallState(
    val supported: Boolean,
    val installed: Boolean,
    val phase: InstallPhase,
    val progress: Float? = null,
    val detail: String = "",
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val error: String? = null
)

data class TerminalEntry(
    val id: Long,
    val command: String,
    val stdout: String = "",
    val stderr: String = "",
    val combinedOutput: String = "",
    val exitCode: Int? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    val output: String get() = combinedOutput.trimEnd()
}

data class ErrorEntry(
    val id: Long = System.currentTimeMillis(),
    val command: String,
    val message: String,
    val exitCode: Int,
    val type: String = "COMMAND",
    val timestamp: Long = System.currentTimeMillis()
)

data class TerminalState(
    val entries: List<TerminalEntry> = emptyList(),
    val errors: List<ErrorEntry> = emptyList(),
    val history: List<String> = emptyList(),
    val running: Boolean = false,
    val activeCommandId: Long? = null,
    val workingDirectory: String = "",
    val runtimeMode: RuntimeMode = RuntimeMode.ANDROID,
    val ubuntu: UbuntuInstallState = UbuntuInstallState(
        supported = false,
        installed = false,
        phase = InstallPhase.NOT_INSTALLED
    ),
    val sessionMessage: String = "Hazırdır"
)
