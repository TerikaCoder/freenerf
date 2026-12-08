package dev.freenerf.app.net

import dev.freenerf.app.data.AppSettings
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Properties
import java.util.Vector

/** Connection details for the optional remote host. */
data class SshConfig(
    val host: String = "",
    val port: Int = 22,
    val user: String = "",
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val remoteDir: String = "",
) {
    val configured: Boolean
        get() = host.isNotBlank() && user.isNotBlank() &&
            (password.isNotBlank() || privateKey.isNotBlank())

    val label: String
        get() = if (host.isBlank()) "not configured"
        else formatSshWorkspaceLabel(user, remoteDir.ifBlank { "~" })
}

data class SshDirectoryListing(
    val path: String,
    val directories: List<String>,
)

data class SshTerminalResult(
    val output: String,
    val workingDirectory: String,
    val requiresConfirmation: Boolean = false,
)

/**
 * Small SSH client used by the Remote settings tab and by the agent's
 * `ssh_exec` / `ssh_read_file` / `ssh_write_file` / `ssh_list_files` tools.
 *
 * Uses JSch (mwiede fork). The agent runtime calls [execute] through the JNI
 * bridge with a JSON request and gets a JSON envelope back.
 */
object SshClient {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val MAX_OUTPUT = 40_000
    private const val MAX_TERMINAL_FILE_BYTES = 256 * 1024
    private const val MAX_TERMINAL_LISTING = 500

    fun test(config: SshConfig): String = run(config) { session ->
        val out = runCommand(session, "pwd && uname -a 2>/dev/null || pwd", 15_000)
        "Connected to ${config.label}\n$out"
    }

    fun workspacePath(config: SshConfig): String = withSftp(config) { sftp ->
        resolveDirectory(sftp, config.remoteDir)
    }

    fun listDirectories(config: SshConfig, path: String): SshDirectoryListing =
        withSftp(config) { sftp ->
            val directory = resolveDirectory(sftp, path.ifBlank { config.remoteDir })
            val entries = sftp.ls(directory)
            val directories = buildList {
                for (entry in entries) {
                    val item = entry as ChannelSftp.LsEntry
                    if (item.filename != "." && item.filename != ".." && item.attrs.isDir) {
                        add(item.filename)
                    }
                }
            }.sortedBy { it.lowercase() }
            SshDirectoryListing(directory, directories)
        }

    fun execute(config: SshConfig, request: JSONObject): JSONObject = try {
        val op = request.optString("op")
        val path = request.optString("path")
        val output = when (op) {
            "exec", "verify" -> {
                val command = request.optString("command")
                require(command.isNotBlank()) { "A command is required" }
                val timeout = request.optLong("timeout", 120).coerceIn(1, 600) * 1000
                run(config) { session -> runCommand(session, command, timeout) }
            }

            "read_file" -> {
                require(path.isNotBlank()) { "A path is required" }
                run(config) { session -> readFile(session, resolve(config, path)) }
            }
            "write_file" -> {
                require(path.isNotBlank()) { "A path is required" }
                run(config) { session ->
                    writeFile(session, resolve(config, path), request.optString("content"))
                }
            }
            "list_files" -> {
                val target = if (path.isBlank()) config.remoteDir else resolve(config, path)
                run(config) { session -> list(session, target.ifBlank { "." }) }
            }
            else -> error("Unknown SSH operation: $op")
        }
        if (op == "verify") {
            val exitCode = output.lineSequence()
                .firstOrNull { it.startsWith("Exit code: ") }
                ?.substringAfter("Exit code: ")
                ?.toIntOrNull()
            require(exitCode == 0) {
                "Remote verification failed (exit code ${exitCode ?: "unknown"}):\n$output"
            }
        }
        JSONObject().put("ok", true).put("output", output.take(MAX_OUTPUT))
    } catch (error: Throwable) {
        JSONObject()
            .put("ok", false)
            .put("error", error.message ?: error.javaClass.simpleName)
    }

    fun executeTerminalCommand(
        config: SshConfig,
        workingDirectory: String,
        commandLine: String,
        confirmed: Boolean = false,
        enabledCommands: Set<String> = AppSettings.DEFAULT_SSH_TERMINAL_COMMANDS,
    ): SshTerminalResult = run(config) { session ->
        withSftp(session) { sftp ->
            val root = sftp.realpath(resolveDirectory(sftp, config.remoteDir))
            require(root != "/") { "SSH terminal is disabled when the workspace is the server root." }
            val requestedCwd = workingDirectory
                .takeUnless { it.isBlank() || it == config.remoteDir.trim() }
                ?: root
            val cwd = canonicalExistingPath(
                sftp,
                root,
                root,
                requestedCwd,
                directory = true,
            )
            val args = tokenizeScopedCommand(commandLine)
            require(args.isNotEmpty()) { "Enter a command, or run help." }
            val command = args.first().lowercase()
            require(isScopedTerminalCommandEnabled(command, enabledCommands)) {
                if (command in AppSettings.SSH_TERMINAL_COMMANDS) {
                    "Command '$command' is disabled in Settings → SSH → Terminal commands."
                } else {
                    "Unsupported command '$command'. Run help for the workspace-safe command list."
                }
            }
            val parameters = args.drop(1)
            val result = when (command) {
                "help" -> {
                    requireNoArguments(command, parameters)
                    SshTerminalResult(terminalHelp(enabledCommands), cwd)
                }
                "pwd" -> {
                    requireNoArguments(command, parameters)
                    SshTerminalResult(cwd, cwd)
                }
                "clear" -> {
                    requireNoArguments(command, parameters)
                    SshTerminalResult("\u001B[2J\u001B[H", cwd)
                }
                "ls" -> terminalList(sftp, root, cwd, parameters)
                "cd" -> terminalChangeDirectory(sftp, root, cwd, parameters)
                "cat" -> terminalReadFile(sftp, root, cwd, parameters)
                "mkdir", "touch", "rm", "rmdir", "mv", "cp" ->
                    terminalMutation(sftp, root, cwd, command, parameters, confirmed)
                else -> error("Unsupported command '$command'.")
            }
            result.copy(output = result.output.take(MAX_OUTPUT))
        }
    }

    private fun terminalList(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        args: List<String>,
    ): SshTerminalResult {
        require(args.size <= 1) { "Usage: ls [path]" }
        val directory = args.singleOrNull()
            ?.let { canonicalExistingPath(sftp, root, cwd, it, directory = true) }
            ?: cwd
        val entries = (sftp.ls(directory) as? Vector<*>)
            ?: throw IOException("Could not list $directory.")
        val lines = entries.asSequence()
            .filterIsInstance<ChannelSftp.LsEntry>()
            .filter { it.filename != "." && it.filename != ".." }
            .take(MAX_TERMINAL_LISTING)
            .sortedBy { it.filename.lowercase() }
            .map { entry ->
                val name = entry.filename.filter { it >= ' ' && it != '\u001B' }
                if (entry.attrs.isDir) "\u001B[1;34m$name/\u001B[0m" else name
            }
            .toList()
        val output = if (lines.isEmpty()) "Directory is empty." else lines.joinToString("\n")
        return SshTerminalResult(output, cwd)
    }

    private fun terminalChangeDirectory(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        args: List<String>,
    ): SshTerminalResult {
        require(args.size == 1) { "Usage: cd <workspace-folder>" }
        val directory = canonicalExistingPath(sftp, root, cwd, args.single(), directory = true)
        return SshTerminalResult(directory, directory)
    }

    private fun terminalReadFile(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        args: List<String>,
    ): SshTerminalResult {
        require(args.size == 1) { "Usage: cat <file>" }
        val file = canonicalExistingPath(sftp, root, cwd, args.single(), directory = false)
        val attrs = sftp.lstat(file)
        require(attrs.isReg) { "Only regular files can be read." }
        require(attrs.size <= MAX_TERMINAL_FILE_BYTES) {
            "Files larger than ${MAX_TERMINAL_FILE_BYTES / 1024} KB cannot be displayed."
        }
        val text = sftp.get(file).use(::readTerminalBytes).toString(Charsets.UTF_8)
        return SshTerminalResult(text, cwd)
    }

    private fun terminalMutation(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        command: String,
        args: List<String>,
        confirmed: Boolean,
    ): SshTerminalResult {
        require(command in setOf("mkdir", "touch", "rm", "rmdir", "mv", "cp")) {
            "Unsupported mutation command."
        }
        validateTerminalMutationArguments(command, args)
        if (!confirmed) {
            return SshTerminalResult(
                output = "Confirmation required before running: $command ${args.joinToString(" ")}",
                workingDirectory = cwd,
                requiresConfirmation = true,
            )
        }

        when (command) {
            "mkdir" -> {
                val target = canonicalNewPath(sftp, root, cwd, args[0])
                sftp.mkdir(target)
            }
            "touch" -> {
                val target = canonicalNewPath(sftp, root, cwd, args[0])
                if (pathExists(sftp, target)) {
                    val attrs = sftp.lstat(target)
                    require(attrs.isReg) { "touch only supports regular files." }
                    return SshTerminalResult("File already exists; left unchanged.", cwd)
                }
                sftp.put(ByteArrayInputStream(ByteArray(0)), target)
            }
            "rm" -> {
                val target = canonicalExistingPath(sftp, root, cwd, args[0], directory = false)
                require(sftp.lstat(target).isReg) { "rm only removes one regular file; directories are not allowed." }
                sftp.rm(target)
            }
            "rmdir" -> {
                val target = canonicalExistingPath(sftp, root, cwd, args[0], directory = true)
                require(target != root) { "The workspace root cannot be removed." }
                val children = sftp.ls(target) as? Vector<*>
                    ?: throw IOException("Could not inspect directory contents.")
                require(children.filterIsInstance<ChannelSftp.LsEntry>()
                    .all { it.filename == "." || it.filename == ".." }) {
                    "rmdir only removes empty directories."
                }
                sftp.rmdir(target)
            }
            "mv", "cp" -> {
                val source = canonicalExistingPath(sftp, root, cwd, args[0], directory = false)
                require(sftp.lstat(source).isReg) { "$command only supports regular files." }
                val target = canonicalNewPath(sftp, root, cwd, args[1])
                require(!pathExists(sftp, target)) { "Destination already exists; choose a new name." }
                if (command == "mv") {
                    sftp.rename(source, target)
                } else {
                    val attrs = sftp.lstat(source)
                    require(attrs.size <= MAX_TERMINAL_FILE_BYTES) {
                        "Files larger than ${MAX_TERMINAL_FILE_BYTES / 1024} KB cannot be copied."
                    }
                    val bytes = sftp.get(source).use(::readTerminalBytes)
                    sftp.put(ByteArrayInputStream(bytes), target)
                }
            }
        }
        return SshTerminalResult("\u001B[32m$command completed.\u001B[0m", cwd)
    }

    private fun canonicalExistingPath(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        path: String,
        directory: Boolean,
    ): String {
        val rawPath = resolveTerminalInput(cwd, path)
        val canonical = sftp.realpath(rawPath)
        requireInsideWorkspace(root, canonical)
        val attrs = sftp.lstat(rawPath)
        require(!attrs.isLink) { "Symbolic links are not allowed in the scoped terminal." }
        if (directory) require(attrs.isDir) { "Not a directory: $path" }
        return canonical
    }

    private fun canonicalNewPath(
        sftp: ChannelSftp,
        root: String,
        cwd: String,
        path: String,
    ): String {
        val rawPath = resolveTerminalInput(cwd, path)
        val parent = rawPath.substringBeforeLast('/', "").ifBlank { "/" }
        val name = rawPath.substringAfterLast('/')
        require(name.isNotBlank() && name != "." && name != "..") { "Choose a file or folder name." }
        val canonicalParent = sftp.realpath(parent)
        requireInsideWorkspace(root, canonicalParent)
        require(sftp.lstat(canonicalParent).isDir) { "Destination parent is not a directory." }
        val target = canonicalParent.trimEnd('/') + "/" + name
        requireInsideWorkspace(root, target)
        return target
    }

    private fun resolveTerminalInput(cwd: String, path: String): String {
        val normalized = path.trim()
        require(normalized.isNotBlank()) { "A path is required." }
        require(!normalized.startsWith("~")) { "Home shortcuts are disabled; use a path inside the SSH workspace." }
        return if (normalized.startsWith('/')) normalized else "${cwd.trimEnd('/')}/$normalized"
    }

    private fun requireInsideWorkspace(root: String, path: String) {
        require(isPathWithinWorkspace(root, path)) {
            "That path is outside the configured SSH workspace."
        }
    }

    private fun pathExists(sftp: ChannelSftp, path: String): Boolean =
        try {
            sftp.lstat(path)
            true
        } catch (failure: com.jcraft.jsch.SftpException) {
            if (failure.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) false else throw failure
        }

    private fun requireNoArguments(command: String, args: List<String>) {
        require(args.isEmpty()) { "Usage: $command" }
    }

    private fun readTerminalBytes(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_TERMINAL_FILE_BYTES) {
                "Files larger than ${MAX_TERMINAL_FILE_BYTES / 1024} KB cannot be displayed or copied."
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun withSftp(session: Session, block: (ChannelSftp) -> SshTerminalResult): SshTerminalResult {
        val sftp = session.openChannel("sftp") as ChannelSftp
        sftp.connect(CONNECT_TIMEOUT_MS)
        return try {
            block(sftp)
        } finally {
            sftp.disconnect()
        }

    }

    /** Resolves a possibly relative path against the configured remote directory. */
    fun resolve(config: SshConfig, path: String): String {
        val value = path.trim()
        if (value.startsWith("/") || value.startsWith("~")) return value
        val base = config.remoteDir.trim().trimEnd('/')
        if (base.isEmpty()) return value
        return "$base/$value"
    }

    private fun <T> run(config: SshConfig, block: (Session) -> T): T {
        require(config.configured) {
            "No SSH host is configured. Add one in Settings → SSH."
        }
        var session: Session? = null
        try {
            val jsch = JSch()
            if (config.privateKey.isNotBlank()) {
                val name = "freenerf-${config.host}"
                jsch.addIdentity(
                    name,
                    config.privateKey.trim().toByteArray(Charsets.UTF_8),
                    null,
                    config.passphrase.takeIf { it.isNotBlank() }?.toByteArray(Charsets.UTF_8),
                )
            }
            session = jsch.getSession(config.user.trim(), config.host.trim(), config.port)
            if (config.password.isNotBlank()) session.setPassword(config.password)
            val props = Properties().apply {
                put("StrictHostKeyChecking", "no")
                put("PreferredAuthentications", "publickey,password,keyboard-interactive")
            }
            session.setConfig(props)
            session.connect(CONNECT_TIMEOUT_MS)
            return block(session)
        } finally {
            runCatching { session?.disconnect() }
        }
    }

    private fun <T> withSftp(config: SshConfig, block: (ChannelSftp) -> T): T =
        run(config) { session ->
            val sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(CONNECT_TIMEOUT_MS)
            try {
                block(sftp)
            } finally {
                sftp.disconnect()
            }
        }

    private fun terminalHelp(enabledCommands: Set<String>): String {
        val commands = enabledCommands.intersect(AppSettings.SSH_TERMINAL_COMMANDS.toSet())
        val readOnly = listOf("pwd", "ls", "cd", "cat").filter { it in commands }
        val changes = listOf("mkdir", "touch", "rm", "rmdir", "mv", "cp")
            .filter { it in commands }
        return buildString {
            append("Scoped SSH terminal\n")
            append("Always available: help, clear\n")
            if (readOnly.isNotEmpty()) append("Read-only: ${readOnly.joinToString(", ")}\n")
            if (changes.isNotEmpty()) {
                append("Changes (confirmation required): ${changes.joinToString(", ")}\n")
            }
            append(
                "Paths stay inside the configured workspace. Shell operators, scripts, " +
                    "symlinks, recursive deletion, and arbitrary commands are disabled.",
            )
        }
    }

    private fun resolveDirectory(sftp: ChannelSftp, requestedPath: String): String {
        val path = resolveSftpPath(sftp.home, sftp.pwd(), requestedPath)
        sftp.cd(path)
        return sftp.pwd()
    }

    private fun runCommand(session: Session, command: String, timeoutMs: Long): String {
        val channel = session.openChannel("exec") as ChannelExec
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        channel.setErrStream(stderr)
        channel.setCommand(command)
        channel.connect(CONNECT_TIMEOUT_MS)
        session.timeout = (timeoutMs / 1000).toInt().coerceAtLeast(1)
        try {
            channel.inputStream.copyTo(stdout)
            while (!channel.isClosed) Thread.sleep(20)
        } finally {
            session.timeout = 0
        }
        val code = channel.exitStatus
        channel.disconnect()
        val out = stdout.toString(Charsets.UTF_8.name())
        val err = stderr.toString(Charsets.UTF_8.name())
        val body = buildString {
            append("Exit code: $code\n")
            append(out)
            if (err.isNotBlank()) {
                if (out.isNotBlank() && !out.endsWith("\n")) append('\n')
                append(err)
            }
        }
        return body.trimEnd().ifEmpty { "Exit code: $code" }
    }

    private fun readFile(session: Session, path: String): String {
        val sftp = session.openChannel("sftp") as ChannelSftp
        sftp.connect(CONNECT_TIMEOUT_MS)
        try {
            val bytes = sftp.get(path).use { it.readBytes() }
            val text = bytes.toString(Charsets.UTF_8)
            return "Read ${bytes.size} bytes from $path\n$text"
        } finally {
            sftp.disconnect()
        }
    }

    private fun writeFile(session: Session, path: String, content: String): String {
        val sftp = session.openChannel("sftp") as ChannelSftp
        sftp.connect(CONNECT_TIMEOUT_MS)
        try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            ByteArrayInputStream(bytes).use { sftp.put(it, path) }
            return "Wrote ${bytes.size} bytes to $path"
        } finally {
            sftp.disconnect()
        }
    }

    private fun list(session: Session, path: String): String {
        val sftp = session.openChannel("sftp") as ChannelSftp
        sftp.connect(CONNECT_TIMEOUT_MS)
        try {
            val entries = sftp.ls(path)
            val lines = buildList {
                for (entry in entries) {
                    val name = entry.filename
                    if (name == "." || name == "..") continue
                    val kind = if (entry.attrs.isDir) "dir " else "file"
                    val size = if (entry.attrs.isDir) "-" else entry.attrs.size.toString()
                    add("$kind ${size.padStart(10)}  $name")
                }
            }.sorted()
            if (lines.isEmpty()) return "Directory $path is empty"
            return "Contents of $path:\n" + lines.joinToString("\n")
        } finally {
            sftp.disconnect()
        }
    }
}

internal fun tokenizeScopedCommand(commandLine: String): List<String> {
    require(commandLine.length <= 1_000) { "Commands must be 1,000 characters or fewer." }
    val forbidden = setOf(';', '|', '&', '>', '<', '$', '`', '(', ')', '{', '}', '[', ']', '*', '?', '\\')
    val result = mutableListOf<String>()
    val token = StringBuilder()
    var quote: Char? = null
    var tokenStarted = false
    for (character in commandLine) {
        require(character == '\t' || character >= ' ') { "Control characters are not allowed." }
        require(character !in forbidden) { "Shell operators and expansions are disabled." }
        when {
            quote == character -> quote = null
            quote == null && (character == '\'' || character == '"') -> {
                quote = character
                tokenStarted = true
            }
            quote == null && character.isWhitespace() -> {
                if (tokenStarted) {
                    result += token.toString()
                    token.clear()
                    tokenStarted = false
                }
            }
            else -> {
                token.append(character)
                tokenStarted = true
            }
        }
    }
    require(quote == null) { "Close the unmatched quote." }
    if (tokenStarted) result += token.toString()
    return result
}

internal fun isScopedTerminalCommandEnabled(command: String, enabledCommands: Set<String>): Boolean =
    command == "help" || command == "clear" ||
        (command in AppSettings.SSH_TERMINAL_COMMANDS && command in enabledCommands)

internal fun validateTerminalMutationArguments(command: String, args: List<String>) {
    val expectedArguments = if (command == "mv" || command == "cp") 2 else 1
    require(args.size == expectedArguments && args.none { it.startsWith("-") }) {
        when (command) {
            "mkdir", "touch", "rm", "rmdir" -> "Usage: $command <path>"
            "mv", "cp" -> "Usage: $command <source-file> <destination-file>"
            else -> "Unsupported mutation command."
        }
    }
}

internal fun isPathWithinWorkspace(root: String, path: String): Boolean {
    val normalizedRoot = root.trimEnd('/').ifBlank { "/" }
    return if (normalizedRoot == "/") {
        path.startsWith('/')
    } else {
        path == normalizedRoot || path.startsWith("$normalizedRoot/")
    }
}

internal fun resolveSftpPath(home: String, current: String, requestedPath: String): String {
    val requested = requestedPath.trim()
    return when {
        requested.isBlank() || requested == "." -> current
        requested == "~" -> home
        requested.startsWith("~/") -> home.trimEnd('/') + requested.removePrefix("~")
        requested.startsWith("/") -> requested
        else -> current.trimEnd('/') + "/" + requested
    }
}
