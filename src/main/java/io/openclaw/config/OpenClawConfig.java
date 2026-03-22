package io.openclaw.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Root application configuration loaded from {@code openclaw.yml}.
 *
 * <p>Config source priority (highest to lowest):
 * <ol>
 *   <li>Explicit path supplied via {@link #load(String)}</li>
 *   <li>{@code $OPENCLAW_CONFIG} environment variable</li>
 *   <li>{@code ~/.openclaw/openclaw.yml}</li>
 *   <li>Classpath-bundled {@code openclaw.yml} (default values)</li>
 * </ol>
 *
 * <p>Environment variable overrides (applied after YAML, always win):
 * <ul>
 *   <li>{@code ANTHROPIC_API_KEY} → llm.anthropic.apiKey</li>
 *   <li>{@code OPENAI_API_KEY}    → llm.openai.apiKey</li>
 *   <li>{@code TELEGRAM_BOT_TOKEN} → channels.telegram.botToken</li>
 * </ul>
 */
public class OpenClawConfig {

    private static final Logger log = LoggerFactory.getLogger(OpenClawConfig.class);

    private GatewayConfig gateway = new GatewayConfig();
    private AgentConfig agent = new AgentConfig();
    private LlmConfig llm = new LlmConfig();
    private ChannelConfig channels = new ChannelConfig();
    private SkillsConfig skills = new SkillsConfig();

    // -------------------------------------------------------------------------
    // Factory
    // -------------------------------------------------------------------------

    /**
     * Load configuration following the priority chain.
     *
     * @param configPath explicit file path (may be null or empty to skip)
     */
    public static OpenClawConfig load(String configPath) {
        OpenClawConfig config = new OpenClawConfig();

        InputStream is = resolveConfigStream(configPath);
        if (is != null) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> yaml = (Map<String, Object>) new Yaml().load(is);
                config.applyYaml(yaml);
            } catch (Exception e) {
                log.warn("Failed to parse config YAML: {}", e.getMessage());
            } finally {
                try { is.close(); } catch (IOException ignored) {}
            }
        }

        config.applyEnvOverrides();
        return config;
    }

    // -------------------------------------------------------------------------
    // Config resolution
    // -------------------------------------------------------------------------

    private static InputStream resolveConfigStream(String configPath) {
        // 1. Explicit path
        if (configPath != null && !configPath.isBlank()) {
            Path p = Path.of(configPath);
            if (Files.exists(p)) {
                try {
                    log.info("Loading config from: {}", p.toAbsolutePath());
                    return Files.newInputStream(p);
                } catch (IOException e) {
                    log.warn("Cannot read config '{}': {}", p, e.getMessage());
                }
            } else {
                log.warn("Config file not found: {}", p.toAbsolutePath());
            }
        }

        // 2. $OPENCLAW_CONFIG env var
        String envPath = System.getenv("OPENCLAW_CONFIG");
        if (envPath != null && !envPath.isBlank()) {
            Path p = Path.of(envPath);
            if (Files.exists(p)) {
                try {
                    log.info("Loading config from $OPENCLAW_CONFIG: {}", p.toAbsolutePath());
                    return Files.newInputStream(p);
                } catch (IOException e) {
                    log.warn("Cannot read $OPENCLAW_CONFIG '{}': {}", p, e.getMessage());
                }
            }
        }

        // 3. ~/.openclaw/openclaw.yml
        Path userConfig = Path.of(System.getProperty("user.home"), ".openclaw", "openclaw.yml");
        if (Files.exists(userConfig)) {
            try {
                log.info("Loading config from: {}", userConfig.toAbsolutePath());
                return Files.newInputStream(userConfig);
            } catch (IOException e) {
                log.warn("Cannot read user config '{}': {}", userConfig, e.getMessage());
            }
        }

        // 4. Classpath bundled default
        InputStream bundled = OpenClawConfig.class.getClassLoader()
                .getResourceAsStream("openclaw.yml");
        if (bundled != null) {
            log.info("Using bundled default config");
            return bundled;
        }

        log.warn("No config file found anywhere — using hardcoded defaults");
        return null;
    }

    // -------------------------------------------------------------------------
    // YAML application
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private void applyYaml(Map<String, Object> root) {
        if (root == null) return;

        if (root.containsKey("gateway")) {
            applyGateway((Map<String, Object>) root.get("gateway"));
        }
        if (root.containsKey("agent")) {
            applyAgent((Map<String, Object>) root.get("agent"));
        }
        if (root.containsKey("llm")) {
            applyLlm((Map<String, Object>) root.get("llm"));
        }
        if (root.containsKey("channels")) {
            applyChannels((Map<String, Object>) root.get("channels"));
        }
        if (root.containsKey("skills")) {
            applySkills((Map<String, Object>) root.get("skills"));
        }
    }

    @SuppressWarnings("unchecked")
    private void applyGateway(Map<String, Object> m) {
        if (m == null) return;
        if (m.containsKey("host")) gateway.setHost((String) m.get("host"));
        if (m.containsKey("port")) gateway.setPort((Integer) m.get("port"));
        if (m.containsKey("auth")) {
            Map<String, Object> auth = (Map<String, Object>) m.get("auth");
            if (auth != null && auth.containsKey("token")) {
                gateway.getAuth().setToken((String) auth.get("token"));
            }
        }
    }

    private void applyAgent(Map<String, Object> m) {
        if (m == null) return;
        if (m.containsKey("provider"))      agent.setProvider((String) m.get("provider"));
        if (m.containsKey("model"))         agent.setModel((String) m.get("model"));
        if (m.containsKey("thinkingLevel")) agent.setThinkingLevel((String) m.get("thinkingLevel"));
        if (m.containsKey("historyLimit"))  agent.setHistoryLimit((Integer) m.get("historyLimit"));
        if (m.containsKey("maxTokens"))     agent.setMaxTokens((Integer) m.get("maxTokens"));
        if (m.containsKey("basePrompt"))    agent.setBasePrompt((String) m.get("basePrompt"));
    }

    @SuppressWarnings("unchecked")
    private void applyLlm(Map<String, Object> m) {
        if (m == null) return;
        if (m.containsKey("anthropic")) {
            Map<String, Object> a = (Map<String, Object>) m.get("anthropic");
            if (a != null && a.containsKey("apiKey")) {
                llm.getAnthropic().setApiKey(resolveEnvPlaceholder((String) a.get("apiKey")));
            }
        }
        if (m.containsKey("openai")) {
            Map<String, Object> o = (Map<String, Object>) m.get("openai");
            if (o != null && o.containsKey("apiKey")) {
                llm.getOpenai().setApiKey(resolveEnvPlaceholder((String) o.get("apiKey")));
            }
        }
        if (m.containsKey("qwen")) {
            Map<String, Object> q = (Map<String, Object>) m.get("qwen");
            if (q != null) {
                if (q.containsKey("apiKey"))  llm.getQwen().setApiKey(resolveEnvPlaceholder((String) q.get("apiKey")));
                if (q.containsKey("baseUrl")) llm.getQwen().setBaseUrl((String) q.get("baseUrl"));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void applyChannels(Map<String, Object> m) {
        if (m == null) return;
        if (m.containsKey("telegram")) {
            Map<String, Object> t = (Map<String, Object>) m.get("telegram");
            if (t == null) return;
            ChannelConfig.TelegramConfig tg = channels.getTelegram();
            if (t.containsKey("enabled"))  tg.setEnabled((Boolean) t.get("enabled"));
            if (t.containsKey("botToken")) tg.setBotToken(resolveEnvPlaceholder((String) t.get("botToken")));
            if (t.containsKey("dmPolicy")) tg.setDmPolicy((String) t.get("dmPolicy"));
            if (t.containsKey("allowlist")) tg.setAllowlist((List<String>) t.get("allowlist"));
        }
        if (m.containsKey("webchat")) {
            Map<String, Object> w = (Map<String, Object>) m.get("webchat");
            if (w == null) return;
            ChannelConfig.WebChatConfig wc = channels.getWebchat();
            if (w.containsKey("enabled")) wc.setEnabled((Boolean) w.get("enabled"));
            if (w.containsKey("port"))    wc.setPort((Integer) w.get("port"));
        }
    }

    @SuppressWarnings("unchecked")
    private void applySkills(Map<String, Object> m) {
        if (m == null) return;
        if (m.containsKey("allowBundled")) {
            skills.setAllowBundled((List<String>) m.get("allowBundled"));
        }
        if (m.containsKey("load")) {
            Map<String, Object> l = (Map<String, Object>) m.get("load");
            if (l != null) {
                SkillsConfig.LoadConfig lc = skills.getLoad();
                if (l.containsKey("watch"))            lc.setWatch((Boolean) l.get("watch"));
                if (l.containsKey("watchDebounceMs"))  lc.setWatchDebounceMs((Integer) l.get("watchDebounceMs"));
            }
        }
    }

    // -------------------------------------------------------------------------
    // Environment variable overrides
    // -------------------------------------------------------------------------

    private void applyEnvOverrides() {
        applyEnv("ANTHROPIC_API_KEY",  llm.getAnthropic()::setApiKey);
        applyEnv("OPENAI_API_KEY",     llm.getOpenai()::setApiKey);
        applyEnv("DASHSCOPE_API_KEY",  llm.getQwen()::setApiKey);
        applyEnv("TELEGRAM_BOT_TOKEN", channels.getTelegram()::setBotToken);
    }

    private static void applyEnv(String envVar, java.util.function.Consumer<String> setter) {
        String value = System.getenv(envVar);
        if (value != null && !value.isBlank()) {
            setter.accept(value);
        }
    }

    /** Resolve {@code ${ENV_VAR}} placeholders from environment variables. */
    private static String resolveEnvPlaceholder(String value) {
        if (value != null && value.startsWith("${") && value.endsWith("}")) {
            String envKey = value.substring(2, value.length() - 1);
            String envVal = System.getenv(envKey);
            return envVal != null ? envVal : "";
        }
        return value != null ? value : "";
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public GatewayConfig getGateway()   { return gateway; }
    public AgentConfig getAgent()       { return agent; }
    public LlmConfig getLlm()           { return llm; }
    public ChannelConfig getChannels()  { return channels; }
    public SkillsConfig getSkills()     { return skills; }
}
