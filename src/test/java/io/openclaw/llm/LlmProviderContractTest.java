package io.openclaw.llm;

import io.openclaw.llm.mock.MockLlmProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Contract tests for {@link LlmProvider}.
 *
 * Every concrete provider implementation must satisfy these invariants.
 * Tests run against {@link MockLlmProvider} here; the same suite can be
 * subclassed for real provider integration tests.
 */
class LlmProviderContractTest {

    private MockLlmProvider provider;
    private LlmRequest      request;

    @BeforeEach
    void setUp() {
        provider = new MockLlmProvider();
        request  = LlmRequest.builder()
            .model("mock-model")
            .maxTokens(256)
            .systemPrompt("You are helpful.")
            .message(LlmMessage.user("Hello!"))
            .build();
    }

    // -------------------------------------------------------------------------
    // getName
    // -------------------------------------------------------------------------

    @Test
    void getNameIsNonBlank() {
        assertFalse(provider.getName().isBlank());
    }

    // -------------------------------------------------------------------------
    // stream — text reply
    // -------------------------------------------------------------------------

    @Test
    void streamEndsWithStopDelta() {
        provider.enqueueText("Hi there!");
        List<LlmDelta> deltas = provider.stream(request).toList();

        assertFalse(deltas.isEmpty());
        assertInstanceOf(LlmDelta.Stop.class, deltas.get(deltas.size() - 1));
    }

    @Test
    void textReplyContainsTextDelta() {
        provider.enqueueText("Hello back!");
        List<LlmDelta> deltas = provider.stream(request).toList();

        assertTrue(deltas.stream().anyMatch(d -> d instanceof LlmDelta.Text t
                && t.text().equals("Hello back!")));
    }

    @Test
    void stopDeltaForTextHasEndTurnReason() {
        provider.enqueueText("reply");
        LlmDelta.Stop stop = lastStop(provider.stream(request));
        assertEquals(StopReason.END_TURN, stop.reason());
    }

    @Test
    void stopDeltaCarriesUsage() {
        provider.enqueueText("reply", new LlmUsage(42, 7));
        LlmDelta.Stop stop = lastStop(provider.stream(request));
        assertEquals(42, stop.usage().inputTokens());
        assertEquals(7,  stop.usage().outputTokens());
    }

    // -------------------------------------------------------------------------
    // stream — tool call reply
    // -------------------------------------------------------------------------

    @Test
    void toolCallReplyHasCorrectSequence() {
        provider.enqueueToolCall("c1", "read_file", "{\"path\":\"/tmp/x\"}");
        List<LlmDelta> deltas = provider.stream(request).toList();

        assertInstanceOf(LlmDelta.ToolCallStart.class, deltas.get(0));
        assertInstanceOf(LlmDelta.ToolCallInput.class, deltas.get(1));
        assertInstanceOf(LlmDelta.Stop.class,          deltas.get(2));
    }

    @Test
    void toolCallStartCarriesCallIdAndName() {
        provider.enqueueToolCall("call-42", "bash", "{\"cmd\":\"ls\"}");
        LlmDelta.ToolCallStart start = (LlmDelta.ToolCallStart) provider.stream(request).toList().get(0);
        assertEquals("call-42", start.callId());
        assertEquals("bash",    start.toolName());
    }

    @Test
    void toolCallStopReasonIsToolUse() {
        provider.enqueueToolCall("c1", "bash", "{}");
        LlmDelta.Stop stop = lastStop(provider.stream(request));
        assertEquals(StopReason.TOOL_USE, stop.reason());
    }

    // -------------------------------------------------------------------------
    // stream — empty queue throws
    // -------------------------------------------------------------------------

    @Test
    void streamThrowsWhenQueueEmpty() {
        assertThrows(LlmProvider.LlmException.class, () -> provider.stream(request));
    }

    @Test
    void llmExceptionHasNonBlankCode() {
        LlmProvider.LlmException ex = assertThrows(LlmProvider.LlmException.class,
            () -> provider.stream(request));
        assertFalse(ex.getErrorCode().isBlank());
    }

    // -------------------------------------------------------------------------
    // Request capture
    // -------------------------------------------------------------------------

    @Test
    void requestIsCaptured() {
        provider.enqueueText("ok");
        provider.stream(request).toList();
        assertEquals(1, provider.getCapturedRequests().size());
        assertSame(request, provider.lastRequest());
    }

    @Test
    void multipleRequestsAreCapturedInOrder() {
        provider.enqueueText("one");
        provider.enqueueText("two");

        LlmRequest req2 = LlmRequest.builder()
            .model("mock-model").maxTokens(64)
            .message(LlmMessage.user("second")).build();

        provider.stream(request).toList();
        provider.stream(req2).toList();

        assertEquals(2, provider.getCapturedRequests().size());
        assertSame(req2, provider.getCapturedRequests().get(1));
    }

    // -------------------------------------------------------------------------
    // MockLlmProvider specifics — reset
    // -------------------------------------------------------------------------

    @Test
    void resetClearsCapturedRequests() {
        provider.enqueueText("hi");
        provider.stream(request).toList();
        provider.reset();
        assertTrue(provider.getCapturedRequests().isEmpty());
    }

    @Test
    void resetClearsPendingReplies() {
        provider.enqueueText("hi");
        assertEquals(1, provider.pendingReplies());
        provider.reset();
        assertEquals(0, provider.pendingReplies());
    }

    // -------------------------------------------------------------------------
    // LlmRequest builder validation
    // -------------------------------------------------------------------------

    @Test
    void requestBuilderRequiresModel() {
        assertThrows(IllegalStateException.class, () ->
            LlmRequest.builder().maxTokens(100).message(LlmMessage.user("hi")).build());
    }

    @Test
    void requestBuilderRequiresMessages() {
        assertThrows(IllegalStateException.class, () ->
            LlmRequest.builder().model("m").maxTokens(100).build());
    }

    @Test
    void requestBuilderRequiresPositiveMaxTokens() {
        assertThrows(IllegalStateException.class, () ->
            LlmRequest.builder().model("m").maxTokens(0).message(LlmMessage.user("hi")).build());
    }

    // -------------------------------------------------------------------------
    // LlmMessage helpers
    // -------------------------------------------------------------------------

    @Test
    void userFactoryCreatesUserRoleWithText() {
        LlmMessage m = LlmMessage.user("hello");
        assertEquals(MessageRole.USER, m.role());
        assertEquals("hello", m.textContent());
    }

    @Test
    void assistantFactoryCreatesAssistantRole() {
        LlmMessage m = LlmMessage.assistant("bye");
        assertEquals(MessageRole.ASSISTANT, m.role());
        assertEquals("bye", m.textContent());
    }

    @Test
    void textContentConcatenatesBlocks() {
        LlmMessage m = LlmMessage.assistant(List.of(
            new ContentBlock.Text("foo"),
            new ContentBlock.Text("bar")
        ));
        assertEquals("foobar", m.textContent());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static LlmDelta.Stop lastStop(Stream<LlmDelta> stream) {
        List<LlmDelta> deltas = stream.toList();
        LlmDelta last = deltas.get(deltas.size() - 1);
        assertInstanceOf(LlmDelta.Stop.class, last);
        return (LlmDelta.Stop) last;
    }
}
