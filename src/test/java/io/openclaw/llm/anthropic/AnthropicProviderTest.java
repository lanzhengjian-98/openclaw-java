package io.openclaw.llm.anthropic;

import io.openclaw.llm.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link AnthropicProvider} using an injected {@link AnthropicProvider.SseTransport}.
 * No real HTTP calls are made.
 */
class AnthropicProviderTest {

    private LlmRequest request;

    @BeforeEach
    void setUp() {
        request = LlmRequest.builder()
            .model("claude-sonnet-4-6")
            .maxTokens(1024)
            .systemPrompt("Be helpful.")
            .message(LlmMessage.user("Hello!"))
            .build();
    }

    // -------------------------------------------------------------------------
    // Successful stream
    // -------------------------------------------------------------------------

    @Test
    void streamReturnsTextAndStop() {
        AnthropicProvider provider = withTextReply("Hi there!", 10, 3);
        List<LlmDelta> deltas = provider.stream(request).toList();

        assertFalse(deltas.isEmpty());
        assertInstanceOf(LlmDelta.Text.class, deltas.get(0));
        assertInstanceOf(LlmDelta.Stop.class, deltas.getLast());
    }

    @Test
    void streamTextContent() {
        AnthropicProvider provider = withTextReply("Hello back!", 5, 2);
        String text = provider.stream(request)
            .filter(d -> d instanceof LlmDelta.Text)
            .map(d -> ((LlmDelta.Text) d).text())
            .reduce("", String::concat);

        assertEquals("Hello back!", text);
    }

    @Test
    void streamStopCarriesUsage() {
        AnthropicProvider provider = withTextReply("ok", 42, 7);
        LlmDelta.Stop stop = (LlmDelta.Stop) provider.stream(request).toList().getLast();
        assertEquals(42, stop.usage().inputTokens());
        assertEquals(7,  stop.usage().outputTokens());
    }

    @Test
    void getNameReturnsAnthropic() {
        AnthropicProvider provider = withTextReply("hi", 1, 1);
        assertEquals("anthropic", provider.getName());
    }

    // -------------------------------------------------------------------------
    // Retry logic
    // -------------------------------------------------------------------------

    @Test
    void retriesOnce429ThenSucceeds() {
        AtomicInteger calls = new AtomicInteger(0);
        AnthropicProvider provider = new AnthropicProvider(body -> {
            if (calls.incrementAndGet() == 1) {
                throw new AnthropicProvider.SseTransport.HttpStatusException(429, "rate limited");
            }
            return sseReader(textSse("ok", 1, 1));
        });

        List<LlmDelta> deltas = provider.stream(request).toList();
        assertEquals(2, calls.get());
        assertFalse(deltas.isEmpty());
    }

    @Test
    void retriesOn500ThenSucceeds() {
        AtomicInteger calls = new AtomicInteger(0);
        AnthropicProvider provider = new AnthropicProvider(body -> {
            if (calls.incrementAndGet() < 3) {
                throw new AnthropicProvider.SseTransport.HttpStatusException(500, "server error");
            }
            return sseReader(textSse("ok", 1, 1));
        });

        List<LlmDelta> deltas = provider.stream(request).toList();
        assertEquals(3, calls.get());
        assertFalse(deltas.isEmpty());
    }

    @Test
    void exhaustedRetriesThrowsLlmException() {
        AnthropicProvider provider = new AnthropicProvider(body -> {
            throw new AnthropicProvider.SseTransport.HttpStatusException(500, "always fails");
        });

        assertThrows(LlmProvider.LlmException.class, () -> provider.stream(request).toList());
    }

    @Test
    void nonRetryableStatusThrowsImmediately() {
        AtomicInteger calls = new AtomicInteger(0);
        AnthropicProvider provider = new AnthropicProvider(body -> {
            calls.incrementAndGet();
            throw new AnthropicProvider.SseTransport.HttpStatusException(401, "unauthorized");
        });

        assertThrows(LlmProvider.LlmException.class, () -> provider.stream(request).toList());
        assertEquals(1, calls.get(), "Should not retry on 401");
    }

    @Test
    void ioExceptionWrappedAsLlmException() {
        AnthropicProvider provider = new AnthropicProvider(body -> {
            throw new java.io.IOException("connection reset");
        });

        LlmProvider.LlmException ex = assertThrows(LlmProvider.LlmException.class,
            () -> provider.stream(request).toList());
        assertEquals("io_error", ex.getErrorCode());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static AnthropicProvider withTextReply(String text, int in, int out) {
        return new AnthropicProvider(body -> sseReader(textSse(text, in, out)));
    }

    private static BufferedReader sseReader(String sse) {
        return new BufferedReader(new StringReader(sse));
    }

    private static String textSse(String text, int inputTokens, int outputTokens) {
        return """
            data: {"type":"message_start","message":{"id":"msg-1","usage":{"input_tokens":%d}}}

            data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}

            data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"%s"}}

            data: {"type":"content_block_stop","index":0}

            data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":%d}}

            data: {"type":"message_stop"}
            """.formatted(inputTokens, text, outputTokens);
    }
}
