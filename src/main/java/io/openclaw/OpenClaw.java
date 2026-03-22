package io.openclaw;

import io.openclaw.agent.AgentContext;
import io.openclaw.agent.AgentRuntime;
import io.openclaw.channel.telegram.*;
import io.openclaw.config.ChannelConfig;
import io.openclaw.config.OpenClawConfig;
import io.openclaw.gateway.GatewayServer;
import io.openclaw.gateway.RpcDispatcher;
import io.openclaw.gateway.handlers.*;
import io.openclaw.memory.MemoryEngine;
import io.openclaw.memory.MemoryStore;
import io.openclaw.router.MessageRouter;
import io.openclaw.security.AuthManager;
import io.openclaw.session.SessionManager;
import io.openclaw.session.store.SessionStore;
import io.openclaw.skill.SkillRegistry;
import io.openclaw.tool.ToolPolicy;
import io.openclaw.tool.ToolRegistry;
import io.openclaw.tool.builtin.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * OpenClaw Java — Your personal AI assistant. Any OS. Any Platform.
 *
 * <p>Entry point and CLI command handler. Starts the Gateway WebSocket
 * control plane, wires all channels and agents, and loads skills.
 *
 * <p>Startup sequence:
 * <ol>
 *   <li>Load {@link OpenClawConfig} (YAML + env overrides)</li>
 *   <li>Build {@link AgentRuntime} (LLM provider + session store + tools)</li>
 *   <li>Build {@link AgentContext} (system prompt + skills + memory)</li>
 *   <li>Start enabled channels (Telegram, …)</li>
 *   <li>Start Gateway WebSocket server</li>
 *   <li>Register JVM shutdown hook for graceful stop</li>
 * </ol>
 */
@Command(
    name = "openclaw",
    mixinStandardHelpOptions = true,
    version = "openclaw-java 0.1.0",
    description = "Your personal AI assistant. Any OS. Any Platform. The lobster way. \uD83E\uDD9E"
)
public class OpenClaw implements Callable<Integer> {

    private static final Logger log = LoggerFactory.getLogger(OpenClaw.class);

    @Option(names = {"--config", "-c"}, description = "Path to config file", defaultValue = "openclaw.yml")
    private String configPath;

    @Option(names = {"--port", "-p"}, description = "Gateway WebSocket port (overrides config)")
    private Integer port;

    // -------------------------------------------------------------------------
    // Sub-commands
    // -------------------------------------------------------------------------

    @Command(name = "onboard", description = "Initial setup and onboarding")
    public int onboard(
        @Option(names = "--install-daemon", description = "Install as system daemon") boolean daemon
    ) {
        System.out.println("===========================================");
        System.out.println("  Welcome to OpenClaw Java \uD83E\uDD9E");
        System.out.println("===========================================");
        Path userConfig = Path.of(System.getProperty("user.home"), ".openclaw", "openclaw.yml");
        System.out.println("Create your config at: " + userConfig);
        System.out.println("Required fields:");
        System.out.println("  llm.anthropic.apiKey  (or set ANTHROPIC_API_KEY env var)");
        System.out.println("  channels.telegram.botToken  (or set TELEGRAM_BOT_TOKEN env var)");
        System.out.println("  channels.telegram.enabled: true");
        if (daemon) {
            System.out.println("Installing as system daemon — not yet implemented.");
        }
        System.out.println("\nRun `openclaw start` to launch.");
        return 0;
    }

    @Command(name = "start", description = "Start the OpenClaw gateway and agents")
    public int start() throws Exception {
        return call();
    }

    // -------------------------------------------------------------------------
    // Main startup
    // -------------------------------------------------------------------------

    @Override
    public Integer call() throws Exception {
        log.info("\uD83E\uDD9E  Starting OpenClaw Java v0.1.0");

        // ── 1. Configuration ────────────────────────────────────────────────
        OpenClawConfig config = OpenClawConfig.load(configPath);
        if (port != null) config.getGateway().setPort(port);

        // ── 2. Ensure data directories ──────────────────────────────────────
        Path homeDir      = Path.of(System.getProperty("user.home"), ".openclaw");
        Path sessionsDir  = homeDir.resolve("sessions");
        Path memoryDir    = homeDir.resolve("memory");
        Files.createDirectories(sessionsDir);
        Files.createDirectories(memoryDir);

        // ── 3. Session infrastructure ────────────────────────────────────────
        SessionManager sessionManager = new SessionManager();
        SessionStore   sessionStore   = new SessionStore(sessionsDir);

        // ── 4. Memory ────────────────────────────────────────────────────────
        MemoryStore  memoryStore  = new MemoryStore(memoryDir);
        MemoryEngine memoryEngine = new MemoryEngine(memoryStore);

        // ── 5. LLM Provider ─────────────────────────────────────────────────
        io.openclaw.llm.LlmProvider llmProvider = buildLlmProvider(config);

        // ── 6. Tool registry ─────────────────────────────────────────────────
        ToolRegistry toolRegistry = new ToolRegistry(ToolPolicy.allowAll());
        toolRegistry.register(new ReadFileTool());
        toolRegistry.register(new WriteFileTool());
        toolRegistry.register(new BashTool());
        toolRegistry.register(new MemorySaveTool());
        log.info("Registered {} built-in tool(s)", toolRegistry.size());

        // ── 7. Skills ────────────────────────────────────────────────────────
        SkillRegistry skillRegistry = new SkillRegistry(config);
        skillRegistry.loadSkills();
        log.info("Loaded {} skill(s)", skillRegistry.getSkillCount());

        // ── 8. Agent context ─────────────────────────────────────────────────
        AgentContext agentContext = AgentContext.builder()
            .agentId("main")
            .agentName("Claw")
            .model(config.getAgent().getModel())
            .basePrompt(config.getAgent().getBasePrompt())
            .tools(toolRegistry.getToolDefinitions())
            .skillSnippets(skillRegistry.getSkillSnippets())
            .memorySnippet(memoryEngine.buildSnippet(""))  // warm context load
            .build();

        // ── 9. Agent runtime ─────────────────────────────────────────────────
        AgentRuntime agentRuntime = new AgentRuntime(
            llmProvider, sessionManager, sessionStore,
            toolRegistry, config.getAgent().getHistoryLimit());

        // ── 10. Channels ─────────────────────────────────────────────────────
        ChannelRegistry channelRegistry = new ChannelRegistry();
        wireChannels(config, channelRegistry, agentContext, agentRuntime);

        // ── 11. Gateway WebSocket server ─────────────────────────────────────
        AuthManager   authManager = new AuthManager(config);
        RpcDispatcher dispatcher  = new RpcDispatcher();
        dispatcher.register("connect",        new ConnectHandler(authManager));
        dispatcher.register("ping",           (conn, params) -> Map.of("pong", true));
        SessionsHandler sessionsHandler = new SessionsHandler(sessionManager);
        dispatcher.register("session.list",   sessionsHandler.list());
        dispatcher.register("session.get",    sessionsHandler.get());
        dispatcher.register("session.create", sessionsHandler.create());
        dispatcher.register("session.delete", sessionsHandler.delete());

        // Gateway agent.send: log events (Telegram channel has its own dispatcher)
        io.openclaw.agent.AgentEventListener gatewayListener = event ->
            log.debug("gateway agent event: {}", event);
        dispatcher.register("agent.send",
            new AgentSendHandler(agentRuntime, agentContext, gatewayListener));
        dispatcher.register("skills.list",    new SkillsListHandler(skillRegistry));

        GatewayServer gateway = new GatewayServer(config, dispatcher);
        gateway.start();
        log.info("Gateway listening on ws://{}:{}", config.getGateway().getHost(), config.getGateway().getPort());

        // ── 12. Start channels ────────────────────────────────────────────────
        channelRegistry.startAll();

        log.info("\uD83E\uDD9E  OpenClaw is running. Press Ctrl+C to stop.");

        // ── 13. Graceful shutdown ─────────────────────────────────────────────
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down OpenClaw...");
            channelRegistry.stopAll();
            try { gateway.stop(); } catch (Exception e) {
                log.error("Error stopping gateway", e);
            }
            log.info("Goodbye \uD83E\uDD9E");
        }, "shutdown-hook"));

        // Keep main thread alive
        Thread.currentThread().join();
        return 0;
    }

    // -------------------------------------------------------------------------
    // LLM provider factory
    // -------------------------------------------------------------------------

    private io.openclaw.llm.LlmProvider buildLlmProvider(OpenClawConfig config) {
        String provider = config.getAgent().getProvider();
        return switch (provider) {
            case "qwen" -> {
                String key = config.getLlm().getQwen().getApiKey();
                if (key == null || key.isBlank()) {
                    log.warn("DASHSCOPE_API_KEY is not set — LLM calls will fail. " +
                        "Set it via the DASHSCOPE_API_KEY environment variable.");
                }
                String url = config.getLlm().getQwen().getBaseUrl();
                log.info("Using Qwen provider (model: {}, url: {})",
                    config.getAgent().getModel(),
                    (url != null && !url.isBlank()) ? url : "default DashScope");
                yield new io.openclaw.llm.qwen.QwenProvider(key != null ? key : "", url);
            }
            case "anthropic" -> {
                String key = config.getLlm().getAnthropic().getApiKey();
                if (key == null || key.isBlank()) {
                    log.warn("ANTHROPIC_API_KEY is not set — LLM calls will fail. " +
                        "Set it via the ANTHROPIC_API_KEY environment variable.");
                }
                log.info("Using Anthropic provider (model: {})", config.getAgent().getModel());
                yield new io.openclaw.llm.anthropic.AnthropicProvider(key != null ? key : "");
            }
            default -> {
                log.warn("Unknown provider '{}' — falling back to Qwen", provider);
                String key = config.getLlm().getQwen().getApiKey();
                yield new io.openclaw.llm.qwen.QwenProvider(key != null ? key : "");
            }
        };
    }

    // -------------------------------------------------------------------------
    // Channel wiring helpers
    // -------------------------------------------------------------------------

    private void wireChannels(OpenClawConfig config,
                              ChannelRegistry channelRegistry,
                              AgentContext agentContext,
                              AgentRuntime agentRuntime) {
        wireTelegram(config, channelRegistry, agentContext, agentRuntime);
        // Future channels: wireWhatsApp, wireSlack, …
    }

    private void wireTelegram(OpenClawConfig config,
                              ChannelRegistry channelRegistry,
                              AgentContext agentContext,
                              AgentRuntime agentRuntime) {
        ChannelConfig.TelegramConfig tgCfg = config.getChannels().getTelegram();
        if (!tgCfg.isEnabled()) {
            log.info("Telegram channel disabled (set channels.telegram.enabled=true to enable)");
            return;
        }

        String botToken = tgCfg.getBotToken();
        if (botToken == null || botToken.isBlank()) {
            log.warn("Telegram channel enabled but botToken is empty — channel will not start. " +
                "Set TELEGRAM_BOT_TOKEN env var or channels.telegram.botToken in config.");
            return;
        }

        DmPolicy dmPolicy = buildDmPolicy(tgCfg);
        TelegramApiClient apiClient = new TelegramApiClient(botToken);

        MessageRouter router = new MessageRouter(
            agentContext.getAgentId(), "telegram",
            agentContext, agentRuntime, apiClient, dmPolicy);

        TelegramChannel channel = new TelegramChannel(apiClient, router.asCallback());
        channelRegistry.register("telegram", channel);
        log.info("Telegram channel configured (dmPolicy={})", tgCfg.getDmPolicy());
    }

    private DmPolicy buildDmPolicy(ChannelConfig.TelegramConfig cfg) {
        List<String> allowlistStr = cfg.getAllowlist();
        return switch (cfg.getDmPolicy()) {
            case "open"      -> DmPolicy.open();
            case "closed"    -> DmPolicy.closed();
            case "allowlist" -> {
                long[] ids = allowlistStr.stream()
                    .mapToLong(s -> {
                        try { return Long.parseLong(s.trim()); }
                        catch (NumberFormatException e) {
                            log.warn("Invalid Telegram allowlist entry '{}' — skipping", s);
                            return -1L;
                        }
                    })
                    .filter(id -> id > 0)
                    .toArray();
                yield DmPolicy.allowlist(ids);
            }
            default -> {
                log.warn("Unknown dmPolicy '{}' — defaulting to open", cfg.getDmPolicy());
                yield DmPolicy.open();
            }
        };
    }

    // -------------------------------------------------------------------------
    // Entry point
    // -------------------------------------------------------------------------

    public static void main(String[] args) {
        int exitCode = new CommandLine(new OpenClaw()).execute(args);
        System.exit(exitCode);
    }
}
