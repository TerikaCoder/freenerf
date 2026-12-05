package dev.freenerf.app.net

import org.junit.Assert.assertEquals
import org.junit.Test

class SshPathTest {
    @Test
    fun usesRemoteHomeWhenNoWorkspacePathIsConfigured() {
        assertEquals(
            "/home/terika",
            resolveSftpPath("/home/terika", "/home/terika", ""),
        )
    }

    @Test
    fun expandsHomeAndRelativeRemoteWorkspacePaths() {
        assertEquals(
            "/home/terika/projects",
            resolveSftpPath("/home/terika", "/home/terika", "~/projects"),
        )
        assertEquals(
            "/home/terika/projects",
            resolveSftpPath("/home/terika", "/home/terika", "projects"),
        )
    }

    @Test
    fun leavesAbsoluteRemoteWorkspacePathsUnchanged() {
        assertEquals(
            "/data/projects",
            resolveSftpPath("/home/terika", "/home/terika", "/data/projects"),
        )
    }

    @Test
    fun formatsSshWorkspaceWithoutExposingHostAndCompactsLongPaths() {
        assertEquals(
            "u0_a211: /data/data/.../freenerf",
            formatSshWorkspaceLabel(
                "u0_a211",
                "/data/data/com.termux/files/home/freenerf",
            ),
        )
    }

    @Test
    fun keepsShortSshPathsReadable() {
        assertEquals("terika: ~/freenerf", formatSshWorkspaceLabel("terika", "~/freenerf"))
    }
}
