package dev.freenerf.app.net

fun formatSshWorkspaceLabel(user: String, path: String): String {
    val username = user.trim().ifBlank { "SSH" }
    return "$username: ${compactSshPath(path)}"
}

fun compactSshPath(path: String): String {
    val value = path.trim().ifBlank { "~" }
    val parts = value.split('/').filter(String::isNotBlank)
    if (parts.size <= 3) return value

    val prefix = parts.take(2).joinToString("/")
    val root = if (value.startsWith('/')) "/" else ""
    return "$root$prefix/.../${parts.last()}"
}
