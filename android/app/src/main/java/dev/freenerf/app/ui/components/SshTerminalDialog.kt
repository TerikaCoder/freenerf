package dev.freenerf.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.freenerf.app.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val terminalGreen = Color(0xFFB4F1C4)
private val terminalColors = listOf(
    Color(0xFF252525),
    Color(0xFFFF6B6B),
    Color(0xFF8BE28B),
    Color(0xFFFFD166),
    Color(0xFF6CB6FF),
    Color(0xFFC792EA),
    Color(0xFF56D4DD),
    Color(0xFFE6E6E6),
)

@Composable
fun SshTerminalDialog(
    container: AppContainer,
    initialDirectory: String,
    enabledCommands: Set<String>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val output = remember { mutableStateListOf<String>() }
    val scroll = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    var workingDirectory by remember(initialDirectory) { mutableStateOf(initialDirectory) }
    var command by remember { mutableStateOf("") }
    var confirmationCommand by remember { mutableStateOf<Pair<String, String>?>(null) }
    var running by remember { mutableStateOf(false) }

    fun append(text: String) {
        if (text.isNotBlank()) output += text
    }

    fun execute(
        line: String,
        confirmed: Boolean = false,
        directory: String = workingDirectory,
    ) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || running || (confirmationCommand != null && !confirmed)) return
        if (trimmed == "clear") {
            output.clear()
            command = ""
            return
        }
        if (!confirmed) append("\$ $trimmed")
        command = ""
        running = true
        scope.launch {
            try {
                val result = container.executeSshTerminalCommand(
                    workingDirectory = directory,
                    command = trimmed,
                    confirmed = confirmed,
                    enabledCommands = enabledCommands,
                )
                workingDirectory = result.workingDirectory
                if (result.requiresConfirmation) {
                    confirmationCommand = trimmed to directory
                } else {
                    append(result.output)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                append("\u001B[31m${failure.message ?: "Command failed."}\u001B[0m")
            } finally {
                running = false
            }
        }
    }

    LaunchedEffect(Unit) {
        append(
            "\u001B[1;32mFreeNerf scoped SSH terminal\u001B[0m\n" +
                "Only approved built-in commands work inside the configured workspace. " +
                "Run \u001B[1mhelp\u001B[0m for details.",
        )
        focusRequester.requestFocus()
    }
    LaunchedEffect(output.size) { scroll.animateScrollTo(scroll.maxValue) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF101512),
            contentColor = terminalGreen,
        ) {
            Column(
                Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Terminal, contentDescription = null, tint = terminalGreen)
                    Column(
                        Modifier.weight(1f).padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Scoped SSH terminal",
                            style = MaterialTheme.typography.titleMedium,
                            color = terminalGreen,
                        )
                        Text(
                            workingDirectory,
                            style = MaterialTheme.typography.labelSmall,
                            color = terminalGreen.copy(alpha = 0.72f),
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close terminal", tint = terminalGreen)
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF080B09), RoundedCornerShape(14.dp))
                        .verticalScroll(scroll)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    output.forEach { text ->
                        Text(
                            text = ansiText(text),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = terminalGreen,
                        )
                    }
                    if (running) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                Modifier.size(14.dp),
                                color = terminalGreen,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Running…", color = terminalGreen, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                val shortcuts = listOf(
                    "pwd", "ls", "cd ..", "help", "mkdir ",
                    "touch ", "cat ", "rm ", "mv ", "cp ",
                ).filter { shortcut ->
                    val name = shortcut.trim().substringBefore(' ')
                    name == "help" || name in enabledCommands
                }
                shortcuts.chunked(5).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        row.forEach { shortcut ->
                            OutlinedButton(
                                enabled = !running && confirmationCommand == null,
                                onClick = {
                                    command += shortcut
                                    focusRequester.requestFocus()
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                            ) {
                                Text(
                                    shortcut.trim().ifBlank { " " },
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A241D), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$", color = terminalGreen, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = command,
                        onValueChange = { command = it.take(1_000).filter { char -> char != '\n' && char != '\r' } },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onKeyEvent { event ->
                                if (event.key == Key.Enter) {
                                    execute(command)
                                    true
                                } else {
                                    false
                                }
                            },
                        enabled = !running && confirmationCommand == null,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = terminalGreen,
                            fontFamily = FontFamily.Monospace,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { execute(command) }),
                        decorationBox = { inner ->
                            if (command.isEmpty()) {
                                Text(
                                    "Type a scoped command…",
                                    color = terminalGreen.copy(alpha = 0.5f),
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            inner()
                        },
                    )
                    TextButton(
                        enabled = !running && confirmationCommand == null && command.isNotBlank(),
                        onClick = { execute(command) },
                    ) { Text("Run") }
                }
            }
        }
    }

    confirmationCommand?.let { (pending, directory) ->
        AlertDialog(
            onDismissRequest = { confirmationCommand = null },
            title = { Text("Confirm SSH file operation") },
            text = {
                Text(
                    "Run “$pending” inside the configured workspace? This app does not support " +
                        "recursive deletion, arbitrary shell commands, or paths outside this workspace.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmationCommand = null
                        execute(pending, confirmed = true, directory = directory)
                    },
                ) { Text("Run command") }
            },
            dismissButton = {
                TextButton(onClick = { confirmationCommand = null }) { Text("Cancel") }
            },
        )
    }
}

private fun ansiText(input: String): AnnotatedString {
    val safeInput = input.replace(Regex("[\\u0000-\\u0008\\u000B-\\u001A\\u001C-\\u001F]"), "")
    val escape = Regex("\u001B\\[([0-9;]*)m")
    val default = terminalGreen
    return buildAnnotatedString {
        var currentColor = default
        var bold = false
        var lastIndex = 0
        escape.findAll(safeInput).forEach { match ->
            withStyle(SpanStyle(color = currentColor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) {
                append(safeInput.substring(lastIndex, match.range.first))
            }
            val codes = match.groupValues[1].split(';').mapNotNull(String::toIntOrNull).ifEmpty { listOf(0) }
            codes.forEach { code ->
                when {
                    code == 0 -> {
                        currentColor = default
                        bold = false
                    }
                    code == 1 -> bold = true
                    code == 39 -> currentColor = default
                    code in 30..37 -> currentColor = terminalColors[code - 30]
                    code in 90..97 -> currentColor = terminalColors[code - 90].copy(alpha = 0.8f)
                }
            }
            lastIndex = match.range.last + 1
        }
        withStyle(SpanStyle(color = currentColor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) {
            append(safeInput.substring(lastIndex).replace("\u001B", ""))
        }
    }
}
