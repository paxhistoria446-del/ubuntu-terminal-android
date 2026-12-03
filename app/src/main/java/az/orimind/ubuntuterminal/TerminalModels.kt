package az.orimind.ubuntuterminal

data class TerminalLine(
    val command: String,
    val output: String,
    val exitCode: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class ErrorEntry(
    val command: String,
    val message: String,
    val exitCode: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class TerminalState(
    val lines: List<TerminalLine> = emptyList(),
    val errors: List<ErrorEntry> = emptyList(),
    val running: Boolean = false
)
