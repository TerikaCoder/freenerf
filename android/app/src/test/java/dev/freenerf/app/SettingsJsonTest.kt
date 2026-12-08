package dev.freenerf.app

import dev.freenerf.app.data.AppSettings
import dev.freenerf.app.data.InstructionDocument
import dev.freenerf.app.data.SettingsJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsJsonTest {
    @Test
    fun mapsProvidersToConfigKeySlots() {
        val settings = AppSettings(
            provider = "openai-compatible",
            apiKeys = mapOf("openai-compatible" to "sk-test"),
            models = AppSettings.DEFAULT_MODELS + ("openai-compatible" to "my-model"),
        )
        val config = SettingsJson.buildConfig(settings)
        assertEquals("openai-compatible", config.getString("provider"))
        assertEquals("sk-test", config.getJSONObject("api_keys").getString("openai"))
        assertEquals("my-model", config.getJSONObject("models").getString("openai"))
        assertFalse(config.getJSONObject("api_keys").has("openai-compatible"))
    }

    @Test
    fun includesEveryConfigFieldTheRustSideExpects() {
        val config = SettingsJson.buildConfig(AppSettings())
        for (key in listOf(
            "provider", "api_keys", "models", "base_urls", "temperature", "max_tokens",
            "request_timeout", "max_retries", "max_agent_steps", "max_context_chars",
            "retry_forever", "custom_prompt", "streaming", "permission_mode", "image_model",
        )) {
            assertTrue("missing $key", config.has(key))
        }
        assertTrue(config.getBoolean("retry_forever"))
    }

    @Test
    fun appendsNamedMarkdownInstructionsToTheAgentCustomPrompt() {
        val config = SettingsJson.buildConfig(
            settings = AppSettings(customPrompt = "Be concise."),
            instructionDocuments = listOf(
                InstructionDocument(
                    id = "test-id",
                    name = "Project conventions",
                    markdown = "- Keep functions small.",
                ),
                InstructionDocument(
                    id = "test-id-2",
                    name = "API knowledge",
                    markdown = "The API base path is /v2.",
                ),
            ),
        )

        assertEquals(
            "Be concise.\n\n## Project conventions\n\n- Keep functions small." +
                "\n\n## API knowledge\n\nThe API base path is /v2.",
            config.getString("custom_prompt"),
        )
    }

    @Test
    fun parsesLegacyPythonConfigAndNormalizesProvider() {
        val legacy = JSONObject(
            """
            {
              "provider": "openai",
              "api_keys": {"openai": "sk-legacy", "gemini": ""},
              "models": {"openai": "gpt-4o"},
              "base_urls": {"openai": "https://example.test/v1"},
              "temperature": 0.7,
              "max_tokens": 2048,
              "max_agent_steps": 12,
              "permission_mode": "full",
              "streaming": false
            }
            """.trimIndent(),
        )
        val (settings, keys) = SettingsJson.parseConfig(legacy, AppSettings())
        assertEquals("openai-compatible", settings.provider)
        assertEquals("gpt-4o", settings.modelFor("openai-compatible"))
        assertEquals("https://example.test/v1", settings.baseUrls["openai-compatible"])
        assertEquals(0.7f, settings.temperature, 0.001f)
        assertEquals(2048, settings.maxTokens)
        assertEquals(12, settings.maxSteps)
        assertEquals("full", settings.permissionMode)
        assertFalse(settings.streaming)
        assertEquals("sk-legacy", keys["openai-compatible"])
    }

    @Test
    fun ignoresMaskedKeysFromPublicConfig() {
        val public = JSONObject(
            """{"provider":"gemini","api_keys":{"gemini":"********"}}""",
        )
        val (_, keys) = SettingsJson.parseConfig(public, AppSettings())
        assertTrue(keys.isEmpty())
    }

    @Test
    fun keepsKeepAlivePreferenceWhenImportingProviderSettings() {
        val current = AppSettings(
            keepFreeLlmServerWarm = true,
            keepAliveIntervalMinutes = 23,
        )
        val (settings, _) = SettingsJson.parseConfig(
            JSONObject("""{"provider":"freellmapi"}"""),
            current,
        )
        assertTrue(settings.keepFreeLlmServerWarm)
        assertEquals(23, settings.keepAliveIntervalMinutes)
    }

    @Test
    fun keepsNavigationPreferenceWhenImportingProviderSettings() {
        val current = AppSettings(drawerNavigation = true)
        val (settings, _) = SettingsJson.parseConfig(
            JSONObject("""{"provider":"freellmapi"}"""),
            current,
        )
        assertTrue(settings.drawerNavigation)
    }

    @Test
    fun keepsWorkspaceModeWhenImportingProviderSettings() {
        val current = AppSettings(workspaceMode = "ssh")
        val (settings, _) = SettingsJson.parseConfig(
            JSONObject("""{"provider":"freellmapi"}"""),
            current,
        )
        assertEquals("ssh", settings.workspaceMode)
    }

    @Test
    fun keepsLauncherIconWhenImportingProviderSettings() {
        val current = AppSettings(launcherIcon = "violet")
        val (settings, _) = SettingsJson.parseConfig(
            JSONObject("""{"provider":"freellmapi"}"""),
            current,
        )
        assertEquals("violet", settings.launcherIcon)
        assertEquals(AppSettings.THEME_ACCENTS, AppSettings.LAUNCHER_ICONS)
    }

    @Test
    fun keepsSshTerminalCommandChoicesWhenImportingProviderSettings() {
        val current = AppSettings(sshTerminalCommands = setOf("ls", "cat"))
        val (settings, _) = SettingsJson.parseConfig(
            JSONObject("""{"provider":"freellmapi"}"""),
            current,
        )
        assertEquals(setOf("ls", "cat"), settings.sshTerminalCommands)
    }
}
