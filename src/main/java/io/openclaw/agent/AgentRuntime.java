package io.openclaw.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.openclaw.llm.*;
import io.openclaw.session.Session;
import io.openclaw.session.SessionKey;
import io.openclaw.session.SessionManager;
import io.openclaw.session.store.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.*;
import java.util.stream.Stream;

/**
 * Executes a single agent turn: loads history, calls the LLM, handles tool
 * calls in a loop, persists records, and fires {@link AgentEvent}s.
 *
 * <p>{@link #runTurn} blocks until the turn is complete; callers should
 * dispatch it to a virtual thread.
 */
public class AgentRuntime {

    private static final Logger log = LoggerFactory.getLogger(AgentRuntime.class);
    private static final int    MAX_TOOL_ROUNDS  = 10;
    private static final int    DEFAULT_HISTORY  = 40;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final LlmProvider    provider;
    private final SessionManager sessionManager;
    private final SessionStore   sessionStore;
    private final ToolExecutor   toolExecutor;
    private final int            historyLimit;

    public AgentRuntime(LlmProvider provider,
                        SessionManager sessionManager,
                        SessionStore sessionStore,
                        ToolExecutor toolExecutor) {
        this(provider, sessionManager, sessionStore, toolExecutor, DEFAULT_HISTORY);
    }

    public AgentRuntime(LlmProvider provider,
                        SessionManager sessionManager,
                        SessionStore sessionStore,
                        ToolExecutor toolExecutor,
                        int historyLimit) {
        this.provider       = provider;
        this.sessionManager = sessionManager;
        this.sessionStore   = sessionStore;
        this.toolExecutor   = toolExecutor;
        this.historyLimit   = historyLimit;
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Runs a single user-message turn for the given session.
     * Blocks until the turn completes or fails.
     *
     * @param key         identifies the session
     * @param userMessage the human's message text
     * @param ctx         agent context used to build the system prompt
     * @param listener    receives events as the turn progresses
     */
    public void runTurn(SessionKey key, String userMessage,
                        AgentContext ctx, AgentEventListener listener) {

        listener.onEvent(new AgentEvent.TurnStarted(key.toKeyString()));

        Session session = sessionManager.getOrCreate(key);
        if (session.isExpired()) {
            emit(listener, new AgentEvent.TurnFailed("SESSION_EXPIRED",
                "Session is expired: " + key));
            return;
        }
        if (!session.isActive() && session.getState()
                != io.openclaw.session.SessionState.CREATED) {
            emit(listener, new AgentEvent.TurnFailed("SESSION_BUSY",
                "Session is not ready: " + session.getState()));
            return;
        }
        if (session.getState() == io.openclaw.session.SessionState.CREATED) {
            session.activate();
        }

        session.startTurn();
        try {
            executeLoop(key, userMessage, ctx, listener, session);
        } catch (Exception e) {
            log.error("Turn failed for session {}", key, e);
            emit(listener, new AgentEvent.TurnFailed("INTERNAL_ERROR", e.getMessage()));
            // Recover session to ACTIVE so it can be retried
            try { session.endTurn(); } catch (Exception ignored) {}
        }
    }

    // -------------------------------------------------------------------------
    // Turn loop
    // -------------------------------------------------------------------------

    private void executeLoop(SessionKey key, String userMessage,
                             AgentContext ctx, AgentEventListener listener,
                             Session session) throws IOException {

        // Build initial message list from history + new user message
        List<LlmMessage> messages = buildHistory(key);
        messages.add(LlmMessage.user(userMessage));

        // Persist the user message
        append(key, new UserMessageRecord(userMessage, null));

        String systemPrompt = SystemPromptBuilder.build(ctx);
        LlmUsage totalUsage = LlmUsage.ZERO;

        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            LlmRequest request = LlmRequest.builder()
                .model(resolveModel(ctx))
                .maxTokens(4096)
                .systemPrompt(systemPrompt)
                .messages(messages)
                .tools(ctx.getTools())
                .build();

            RoundResult result = streamRound(request, listener);
            totalUsage = totalUsage.add(result.usage());

            if (result.stopReason() == StopReason.END_TURN
                    || result.stopReason() == StopReason.MAX_TOKENS
                    || result.stopReason() == StopReason.STOP_SEQUENCE) {

                // Save assistant reply and finish
                append(key, new AssistantMessageRecord(
                    result.accumulatedText(), totalUsage.inputTokens(), totalUsage.outputTokens()));
                session.endTurn();
                emit(listener, new AgentEvent.TurnCompleted(totalUsage));
                return;
            }

            // TOOL_USE: execute tools, then loop
            if (result.toolCalls().isEmpty()) break; // guard

            // Add assistant message with tool_use blocks
            List<ContentBlock> assistantBlocks = new ArrayList<>();
            if (!result.accumulatedText().isBlank()) {
                assistantBlocks.add(new ContentBlock.Text(result.accumulatedText()));
            }
            for (PendingToolCall tc : result.toolCalls()) {
                JsonNode input = parseJson(tc.inputBuffer().toString());
                assistantBlocks.add(new ContentBlock.ToolUse(tc.callId(), tc.toolName(), input));
                append(key, new ToolCallRecord(tc.callId(), tc.toolName(), input));
            }
            messages.add(LlmMessage.assistant(assistantBlocks));

            // Execute each tool and add results
            for (PendingToolCall tc : result.toolCalls()) {
                JsonNode input = parseJson(tc.inputBuffer().toString());
                emit(listener, new AgentEvent.ToolCallStarted(tc.callId(), tc.toolName()));
                ToolExecutor.ToolResult toolResult = toolExecutor.execute(tc.toolName(), input);
                emit(listener, new AgentEvent.ToolCallCompleted(
                    tc.callId(), toolResult.isError(), toolResult.output()));
                append(key, new ToolResultRecord(tc.callId(), toolResult.isError(),
                    MAPPER.valueToTree(toolResult.output())));
                messages.add(LlmMessage.toolResult(tc.callId(),
                    toolResult.isError(), toolResult.output()));
            }
        }

        // Reached MAX_TOOL_ROUNDS
        append(key, new AssistantMessageRecord("[max tool rounds reached]", 0, 0));
        session.endTurn();
        emit(listener, new AgentEvent.TurnFailed("MAX_TOOL_ROUNDS",
            "Exceeded maximum tool rounds (" + MAX_TOOL_ROUNDS + ")"));
    }

    // -------------------------------------------------------------------------
    // Stream one LLM round
    // -------------------------------------------------------------------------

    private RoundResult streamRound(LlmRequest request, AgentEventListener listener) {
        StringBuilder          accText   = new StringBuilder();
        List<PendingToolCall>  toolCalls = new ArrayList<>();
        Map<String, PendingToolCall> byCallId = new LinkedHashMap<>();
        LlmUsage usage = LlmUsage.ZERO;
        StopReason stopReason = StopReason.END_TURN;

        Stream<LlmDelta> stream = provider.stream(request);
        for (LlmDelta delta : (Iterable<LlmDelta>) stream::iterator) {
            switch (delta) {
                case LlmDelta.Text t -> {
                    accText.append(t.text());
                    emit(listener, new AgentEvent.TextDelta(t.text()));
                }
                case LlmDelta.ToolCallStart s -> {
                    PendingToolCall tc = new PendingToolCall(
                        s.callId(), s.toolName(), new StringBuilder());
                    toolCalls.add(tc);
                    byCallId.put(s.callId(), tc);
                }
                case LlmDelta.ToolCallInput i -> {
                    PendingToolCall tc = byCallId.get(i.callId());
                    if (tc != null) tc.inputBuffer().append(i.jsonFragment());
                }
                case LlmDelta.Stop s -> {
                    usage      = s.usage();
                    stopReason = s.reason();
                }
            }
        }
        return new RoundResult(accText.toString(), toolCalls, stopReason, usage);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private List<LlmMessage> buildHistory(SessionKey key) throws IOException {
        List<LlmMessage> messages = new ArrayList<>();
        List<SessionRecord> records = sessionStore.readLast(key, historyLimit);
        for (SessionRecord rec : records) {
            switch (rec) {
                case UserMessageRecord u ->
                    messages.add(LlmMessage.user(u.getContent()));
                case AssistantMessageRecord a ->
                    messages.add(LlmMessage.assistant(a.getContent()));
                default -> { /* ignore meta-records */ }
            }
        }
        return messages;
    }

    private void append(SessionKey key, SessionRecord record) {
        try { sessionStore.append(key, record); }
        catch (IOException e) { log.warn("Failed to persist record: {}", e.getMessage()); }
    }

    private static void emit(AgentEventListener listener, AgentEvent event) {
        try { listener.onEvent(event); }
        catch (Exception e) { log.warn("Event listener threw", e); }
    }

    private static JsonNode parseJson(String json) {
        if (json.isBlank()) return MAPPER.createObjectNode();
        try { return MAPPER.readTree(json); }
        catch (Exception e) { return MAPPER.createObjectNode(); }
    }

    private static String resolveModel(AgentContext ctx) {
        String model = ctx.getModel();
        return (model != null && !model.isBlank()) ? model : "claude-sonnet-4-6";
    }

    // -------------------------------------------------------------------------
    // Internal records
    // -------------------------------------------------------------------------

    private record RoundResult(
        String accumulatedText,
        List<PendingToolCall> toolCalls,
        StopReason stopReason,
        LlmUsage usage) {}

    private record PendingToolCall(
        String callId,
        String toolName,
        StringBuilder inputBuffer) {}
}
