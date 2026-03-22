package io.openclaw.agent;

import io.openclaw.gateway.RpcHandler;
import io.openclaw.gateway.handlers.AgentSendHandler;
import io.openclaw.llm.*;
import io.openclaw.llm.mock.MockLlmProvider;
import io.openclaw.session.*;
import io.openclaw.session.store.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AgentRuntimeTest {

    @TempDir Path tempDir;

    private MockLlmProvider provider;
    private SessionManager  sessionManager;
    private SessionStore    sessionStore;
    private AgentRuntime    runtime;
    private AgentContext    ctx;
    private SessionKey      key;
    private List<AgentEvent> events;

    @BeforeEach
    void setUp() {
        provider       = new MockLlmProvider();
        sessionManager = new SessionManager();
        sessionStore   = new SessionStore(tempDir);
        runtime        = new AgentRuntime(provider, sessionManager, sessionStore,
                             ToolExecutor.noOp(), 20);
        ctx            = AgentContext.builder()
                             .agentId("test-agent")
                             .agentName("Tester")
                             .basePrompt("Be helpful.")
                             .build();
        key            = SessionKey.main("test-agent");
        events         = new ArrayList<>();
    }

    private void runTurn(String message) {
        runtime.runTurn(key, message, ctx, events::add);
    }

    // -------------------------------------------------------------------------
    // Simple text turn
    // -------------------------------------------------------------------------

    @Test
    void textTurnEmitsTurnStartedTextDeltaAndTurnCompleted() {
        provider.enqueueText("Hello back!");
        runTurn("Hello!");

        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnStarted));
        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.TextDelta td
            && td.text().equals("Hello back!")));
        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnCompleted));
        assertFalse(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnFailed));
    }

    @Test
    void turnCompletedCarriesTotalUsage() {
        provider.enqueueText("Hi!", new LlmUsage(10, 5));
        runTurn("Hello");

        AgentEvent.TurnCompleted tc = events.stream()
            .filter(e -> e instanceof AgentEvent.TurnCompleted)
            .map(e -> (AgentEvent.TurnCompleted) e)
            .findFirst().orElseThrow();

        assertEquals(10, tc.totalUsage().inputTokens());
        assertEquals(5,  tc.totalUsage().outputTokens());
    }

    @Test
    void sessionMovesToActiveAfterTurn() {
        provider.enqueueText("done");
        runTurn("hi");

        Session session = sessionManager.get(key).orElseThrow();
        assertEquals(SessionState.ACTIVE, session.getState());
        assertEquals(1, session.getTurnCount());
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    @Test
    void userAndAssistantMessagesArePersistedToStore() throws Exception {
        provider.enqueueText("My answer.");
        runTurn("My question.");

        List<SessionRecord> records = sessionStore.readAll(key);
        assertTrue(records.stream().anyMatch(r -> r instanceof UserMessageRecord u
            && u.getContent().equals("My question.")));
        assertTrue(records.stream().anyMatch(r -> r instanceof AssistantMessageRecord a
            && a.getContent().equals("My answer.")));
    }

    @Test
    void historyIsLoadedOnSecondTurn() throws Exception {
        // First turn
        provider.enqueueText("First answer.");
        runTurn("First question.");

        // Second turn — the provider should see the history
        provider.enqueueText("Second answer.");
        runTurn("Second question.");

        LlmRequest lastReq = provider.lastRequest();
        // History should contain first Q&A plus second Q = 3 messages
        assertEquals(3, lastReq.getMessages().size());
        assertEquals("First question.",  lastReq.getMessages().get(0).textContent());
        assertEquals("First answer.",    lastReq.getMessages().get(1).textContent());
        assertEquals("Second question.", lastReq.getMessages().get(2).textContent());
    }

    // -------------------------------------------------------------------------
    // Tool call turn
    // -------------------------------------------------------------------------

    @Test
    void toolCallTurnEmitsToolEvents() {
        provider.enqueueToolCall("c1", "bash", "{\"cmd\":\"ls\"}");
        provider.enqueueText("Done.");       // second round after tool result

        runTurn("List files.");

        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.ToolCallStarted ts
            && ts.toolName().equals("bash")));
        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.ToolCallCompleted tc
            && tc.callId().equals("c1")));
        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnCompleted));
    }

    @Test
    void toolCallAndResultArePersistedToStore() throws Exception {
        provider.enqueueToolCall("c1", "bash", "{\"cmd\":\"pwd\"}");
        provider.enqueueText("Here is the result.");

        runTurn("Where am I?");

        List<SessionRecord> records = sessionStore.readAll(key);
        assertTrue(records.stream().anyMatch(r -> r instanceof ToolCallRecord tc
            && tc.getToolName().equals("bash")));
        assertTrue(records.stream().anyMatch(r -> r instanceof ToolResultRecord));
    }

    @Test
    void noOpToolExecutorReturnsEchoResult() {
        provider.enqueueToolCall("c2", "read_file", "{\"path\":\"/x\"}");
        provider.enqueueText("Saw it.");

        runTurn("Read file.");

        AgentEvent.ToolCallCompleted completed = events.stream()
            .filter(e -> e instanceof AgentEvent.ToolCallCompleted)
            .map(e -> (AgentEvent.ToolCallCompleted) e)
            .findFirst().orElseThrow();

        assertFalse(completed.isError());
        assertTrue(completed.output().contains("read_file"));
    }

    // -------------------------------------------------------------------------
    // Error handling
    // -------------------------------------------------------------------------

    @Test
    void llmExceptionEmitsTurnFailed() {
        // Queue nothing → MockLlmProvider throws LlmException
        runTurn("Hello");

        assertTrue(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnFailed));
        assertFalse(events.stream().anyMatch(e -> e instanceof AgentEvent.TurnCompleted));
    }

    @Test
    void sessionRemainsActiveAfterLlmFailure() {
        runTurn("Hello");  // provider queue empty → LlmException → recovery

        Session session = sessionManager.get(key).orElseThrow();
        assertEquals(SessionState.ACTIVE, session.getState());
    }

    // -------------------------------------------------------------------------
    // agent.send RPC handler
    // -------------------------------------------------------------------------

    @Test
    void agentSendHandlerQueuesAndReturnsImmediately() throws Exception {
        provider.enqueueText("async reply");
        List<AgentEvent> handlerEvents = new ArrayList<>();

        AgentSendHandler handler = new AgentSendHandler(runtime, ctx, handlerEvents::add);

        var params = io.openclaw.protocol.FrameCodec.mapper().createObjectNode();
        params.put("sessionKey", key.toKeyString());
        params.put("message",    "Hello!");

        Object result = handler.handle(null, params);
        assertTrue(result.toString().contains("queued=true")
            || result.toString().contains("queued"));
    }

    @Test
    void agentSendHandlerMissingSessionKeyThrows() {
        AgentSendHandler handler = new AgentSendHandler(runtime, ctx, e -> {});
        var params = io.openclaw.protocol.FrameCodec.mapper().createObjectNode();
        params.put("message", "hi");
        assertThrows(RpcHandler.RpcException.class, () -> handler.handle(null, params));
    }

    @Test
    void agentSendHandlerInvalidKeyThrows() {
        AgentSendHandler handler = new AgentSendHandler(runtime, ctx, e -> {});
        var params = io.openclaw.protocol.FrameCodec.mapper().createObjectNode();
        params.put("sessionKey", "bad-key-format");
        params.put("message",    "hi");
        assertThrows(RpcHandler.RpcException.class, () -> handler.handle(null, params));
    }
}
