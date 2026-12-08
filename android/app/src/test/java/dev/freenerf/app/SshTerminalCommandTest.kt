package dev.freenerf.app

import dev.freenerf.app.net.tokenizeScopedCommand
import dev.freenerf.app.net.isScopedTerminalCommandEnabled
import dev.freenerf.app.net.validateTerminalMutationArguments
import dev.freenerf.app.net.isPathWithinWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SshTerminalCommandTest {
    @Test
    fun acceptsQuotedWorkspacePathsAsSingleArguments() {
        assertEquals(
            listOf("cat", "notes for project.md"),
            tokenizeScopedCommand("cat \"notes for project.md\""),
        )
    }

    @Test
    fun rejectsShellOperatorsAndExpansions() {
        listOf(
            "ls; cat /etc/passwd",
            "cat $(whoami)",
            "cat file > other",
            "echo hi | cat",
        ).forEach { command ->
            assertThrows(IllegalArgumentException::class.java) {
                tokenizeScopedCommand(command)
            }
        }
    }

    @Test
    fun rejectsRecursiveDeleteFlagsAndExtraArguments() {
        assertThrows(IllegalArgumentException::class.java) {
            validateTerminalMutationArguments("rm", listOf("-rf", "/"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateTerminalMutationArguments("rm", listOf("file", "other"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateTerminalMutationArguments("mv", listOf("-f", "source", "target"))
        }
    }

    @Test
    fun confinesPathsToTheConfiguredWorkspaceWithoutPrefixConfusion() {
        assertEquals(true, isPathWithinWorkspace("/home/user/project", "/home/user/project/src"))
        assertEquals(true, isPathWithinWorkspace("/home/user/project", "/home/user/project"))
        assertEquals(false, isPathWithinWorkspace("/home/user/project", "/home/user/project-backup"))
        assertEquals(false, isPathWithinWorkspace("/home/user/project", "/etc/passwd"))
        assertEquals(true, isPathWithinWorkspace("/", "/var/log"))
    }

    @Test
    fun terminalCommandAllowlistOnlyEnablesSupportedBuiltIns() {
        assertEquals(true, isScopedTerminalCommandEnabled("ls", setOf("ls")))
        assertEquals(false, isScopedTerminalCommandEnabled("rm", setOf("ls")))
        assertEquals(false, isScopedTerminalCommandEnabled("sh", setOf("sh")))
        assertEquals(true, isScopedTerminalCommandEnabled("help", emptySet()))
        assertEquals(true, isScopedTerminalCommandEnabled("clear", emptySet()))
    }
}
