package az.orimind.ubuntuterminal

data class TerminalEntry(
    val id: Long,
    val command: String,
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    val output: String
        get() = buildString {
            append(stdout)
            if (stderr.isNotBlank()) {
                if (isNotEmpty() && !endsWith("\n")) append('\n')
                append(stderr)
            }
        }.trimEnd()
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
    val sessionMessage: String = "Hazırdır"
)
