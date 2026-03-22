package io.openclaw.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OpenClawConfigTest {

    // -------------------------------------------------------------------------
    // Bundled default config
    // -------------------------------------------------------------------------

    @Test
    void loadsDefaultsFromClasspath() {
        OpenClawConfig config = OpenClawConfig.load(null);

        assertEquals("127.0.0.1", config.getGateway().getHost());
        assertEquals(18789, config.getGateway().getPort());
        assertEquals("qwen",      config.getAgent().getProvider());
        assertEquals("qwen-max",  config.getAgent().getModel());
        assertEquals("medium", config.getAgent().getThinkingLevel());
        assertEquals(40, config.getAgent().getHistoryLimit());
        assertEquals(4096, config.getAgent().getMaxTokens());
        assertFalse(config.getChannels().getTelegram().isEnabled());
        assertEquals("open", config.getChannels().getTelegram().getDmPolicy());
        assertTrue(config.getSkills().getLoad().isWatch());
        assertEquals(250, config.getSkills().getLoad().getWatchDebounceMs());
    }

    // -------------------------------------------------------------------------
    // Loading from a custom file
    // -------------------------------------------------------------------------

    @Test
    void loadsFromExplicitFile(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("test.yml");
        Files.writeString(cfg, """
                gateway:
                  host: "0.0.0.0"
                  port: 9999
                agent:
                  model: "claude-haiku-4-5-20251001"
                  historyLimit: 50
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());

        assertEquals("0.0.0.0", config.getGateway().getHost());
        assertEquals(9999, config.getGateway().getPort());
        assertEquals("claude-haiku-4-5-20251001", config.getAgent().getModel());
        assertEquals(50, config.getAgent().getHistoryLimit());
        // Unspecified fields keep their defaults
        assertEquals("anthropic", config.getAgent().getProvider());
        assertEquals(8192, config.getAgent().getMaxTokens());
    }

    @Test
    void partialYamlKeepsUnspecifiedDefaults(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("partial.yml");
        Files.writeString(cfg, """
                gateway:
                  port: 19000
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());

        assertEquals(19000, config.getGateway().getPort());
        // host not overridden — stays default
        assertEquals("127.0.0.1", config.getGateway().getHost());
    }

    @Test
    void nonExistentFilePathFallsBackToDefaults() {
        OpenClawConfig config = OpenClawConfig.load("/nonexistent/path/openclaw.yml");

        // Should not throw; defaults must be intact
        assertEquals(18789, config.getGateway().getPort());
    }

    // -------------------------------------------------------------------------
    // Gateway auth token
    // -------------------------------------------------------------------------

    @Test
    void loadsGatewayAuthToken(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("auth.yml");
        Files.writeString(cfg, """
                gateway:
                  auth:
                    token: "secret-token-123"
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());
        assertEquals("secret-token-123", config.getGateway().getAuth().getToken());
    }

    // -------------------------------------------------------------------------
    // LLM config
    // -------------------------------------------------------------------------

    @Test
    void loadsLlmApiKeys(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("llm.yml");
        Files.writeString(cfg, """
                llm:
                  anthropic:
                    apiKey: "sk-ant-test"
                  openai:
                    apiKey: "sk-oai-test"
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());
        assertEquals("sk-ant-test", config.getLlm().getAnthropic().getApiKey());
        assertEquals("sk-oai-test", config.getLlm().getOpenai().getApiKey());
    }

    // -------------------------------------------------------------------------
    // Channel config
    // -------------------------------------------------------------------------

    @Test
    void loadsTelegramConfig(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("telegram.yml");
        Files.writeString(cfg, """
                channels:
                  telegram:
                    enabled: true
                    botToken: "1234567890:ABC"
                    dmPolicy: "allowlist"
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());
        ChannelConfig.TelegramConfig tg = config.getChannels().getTelegram();
        assertTrue(tg.isEnabled());
        assertEquals("1234567890:ABC", tg.getBotToken());
        assertEquals("allowlist", tg.getDmPolicy());
    }

    // -------------------------------------------------------------------------
    // Skills config
    // -------------------------------------------------------------------------

    @Test
    void loadsSkillsConfig(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("skills.yml");
        Files.writeString(cfg, """
                skills:
                  allowBundled:
                    - "echo"
                    - "web-search"
                  load:
                    watch: false
                    watchDebounceMs: 500
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());
        assertEquals(2, config.getSkills().getAllowBundled().size());
        assertTrue(config.getSkills().getAllowBundled().contains("echo"));
        assertFalse(config.getSkills().getLoad().isWatch());
        assertEquals(500, config.getSkills().getLoad().getWatchDebounceMs());
    }

    // -------------------------------------------------------------------------
    // ${ENV_VAR} placeholder resolution in YAML values
    // -------------------------------------------------------------------------

    @Test
    void resolvesEnvPlaceholderInLlmApiKey(@TempDir Path tmp) throws IOException {
        // We can't easily inject env vars in unit tests, so verify the placeholder
        // is stripped (resulting in empty string) when the env var is absent.
        Path cfg = tmp.resolve("env.yml");
        Files.writeString(cfg, """
                llm:
                  anthropic:
                    apiKey: "${ANTHROPIC_API_KEY_NONEXISTENT_XYZ}"
                """);

        OpenClawConfig config = OpenClawConfig.load(cfg.toString());
        // Absent env var → resolved to empty string, not the raw "${...}" literal
        assertEquals("", config.getLlm().getAnthropic().getApiKey());
    }

    // -------------------------------------------------------------------------
    // Null / empty input
    // -------------------------------------------------------------------------

    @Test
    void emptyConfigPathFallsBackToDefaults() {
        OpenClawConfig config = OpenClawConfig.load("");
        assertEquals(18789, config.getGateway().getPort());
    }

    @Test
    void defaultInstanceHasNonNullSubConfigs() {
        OpenClawConfig config = OpenClawConfig.load(null);
        assertNotNull(config.getGateway());
        assertNotNull(config.getAgent());
        assertNotNull(config.getLlm());
        assertNotNull(config.getChannels());
        assertNotNull(config.getSkills());
        assertNotNull(config.getGateway().getAuth());
        assertNotNull(config.getLlm().getAnthropic());
        assertNotNull(config.getLlm().getOpenai());
        assertNotNull(config.getChannels().getTelegram());
        assertNotNull(config.getChannels().getWebchat());
        assertNotNull(config.getSkills().getLoad());
    }
}
