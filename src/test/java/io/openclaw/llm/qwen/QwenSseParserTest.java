package io.openclaw.llm.qwen;

import io.openclaw.llm.*;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QwenSseParserTest {

    private static List<LlmDelta> parse(String sse) throws IOException {
        return QwenSseParser.parse(new BufferedReader(new StringReader(sse)));
    }

    // -----------------------------------------------------------------------
    // Text streaming
    // -----------------------------------------------------------------------

    @Test
    void parsesSimpleTextResponse() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{"role":"assistant","content":"Hello"},"index":0,"finish_reason":null}]}
            data: {"choices":[{"delta":{"content":" world"},"index":0,"finish_reason":null}]}
            data: {"choices":[{"delta":{},"index":0,"finish_reason":"stop"}],"usage":{"prompt_tokens":5,"completion_tokens":2}}
            data: [DONE]
            """;
        List<LlmDelta> deltas = parse(sse);

        List<LlmDelta.Text> texts = deltas.stream()
            .filter(d -> d instanceof LlmDelta.Text).map(d -> (LlmDelta.Text) d).toList();
        assertEquals(2, texts.size());
        assertEquals("Hello",  texts.get(0).text());
        assertEquals(" world", texts.get(1).text());
    }

    @Test
    void emitsStopDelta_withUsage() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{"content":"Hi"},"finish_reason":null}]}
            data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":3}}
            data: [DONE]
            """;
        List<LlmDelta> deltas = parse(sse);
        LlmDelta.Stop stop = (LlmDelta.Stop) deltas.get(deltas.size() - 1);
        assertEquals(StopReason.END_TURN, stop.reason());
        assertEquals(10, stop.usage().inputTokens());
        assertEquals(3,  stop.usage().outputTokens());
    }

    @Test
    void alwaysEndsWithStopDelta() throws IOException {
        String sse = "data: [DONE]\n";
        List<LlmDelta> deltas = parse(sse);
        assertFalse(deltas.isEmpty());
        assertInstanceOf(LlmDelta.Stop.class, deltas.get(deltas.size() - 1));
    }

    @Test
    void ignoresMalformedLines() throws IOException {
        String sse = """
            not-a-data-line
            data: {broken json
            data: {"choices":[{"delta":{"content":"ok"},"finish_reason":null}]}
            data: [DONE]
            """;
        List<LlmDelta> deltas = parse(sse);
        List<LlmDelta.Text> texts = deltas.stream()
            .filter(d -> d instanceof LlmDelta.Text).map(d -> (LlmDelta.Text) d).toList();
        assertEquals(1, texts.size());
        assertEquals("ok", texts.get(0).text());
    }

    // -----------------------------------------------------------------------
    // Tool calls
    // -----------------------------------------------------------------------

    @Test
    void parsesToolCallStart_andArguments() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_xyz","type":"function","function":{"name":"read_file","arguments":""}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"{\\"path\\":"}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\\"/etc/hosts\\"}"}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":20,"completion_tokens":10}}
            data: [DONE]
            """;
        List<LlmDelta> deltas = parse(sse);

        LlmDelta.ToolCallStart start = deltas.stream()
            .filter(d -> d instanceof LlmDelta.ToolCallStart)
            .map(d -> (LlmDelta.ToolCallStart) d)
            .findFirst().orElseThrow();
        assertEquals("call_xyz",  start.callId());
        assertEquals("read_file", start.toolName());

        List<LlmDelta.ToolCallInput> inputs = deltas.stream()
            .filter(d -> d instanceof LlmDelta.ToolCallInput)
            .map(d -> (LlmDelta.ToolCallInput) d)
            .toList();
        assertFalse(inputs.isEmpty());
        String allArgs = inputs.stream().map(LlmDelta.ToolCallInput::jsonFragment)
            .reduce("", String::concat);
        assertTrue(allArgs.contains("path"));

        LlmDelta.Stop stop = (LlmDelta.Stop) deltas.get(deltas.size() - 1);
        assertEquals(StopReason.TOOL_USE, stop.reason());
    }

    // -----------------------------------------------------------------------
    // Stop reasons
    // -----------------------------------------------------------------------

    @Test
    void stopReasonLength_mapsToMaxTokens() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{},"finish_reason":"length"}],"usage":{"prompt_tokens":1,"completion_tokens":1}}
            data: [DONE]
            """;
        LlmDelta.Stop stop = (LlmDelta.Stop) parse(sse).stream()
            .filter(d -> d instanceof LlmDelta.Stop).findFirst().orElseThrow();
        assertEquals(StopReason.MAX_TOKENS, stop.reason());
    }

    @Test
    void stopReasonToolCalls_mapsToToolUse() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":1,"completion_tokens":1}}
            data: [DONE]
            """;
        LlmDelta.Stop stop = (LlmDelta.Stop) parse(sse).stream()
            .filter(d -> d instanceof LlmDelta.Stop).findFirst().orElseThrow();
        assertEquals(StopReason.TOOL_USE, stop.reason());
    }

    // -----------------------------------------------------------------------
    // QwenProvider (transport injection)
    // -----------------------------------------------------------------------

    @Test
    void qwenProvider_simpleTextTurn() throws IOException {
        String sse = """
            data: {"choices":[{"delta":{"content":"Hi there!"},"finish_reason":null}]}
            data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":5,"completion_tokens":3}}
            data: [DONE]
            """;
        QwenProvider provider = new QwenProvider(transport -> new BufferedReader(new StringReader(sse)));

        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(LlmMessage.user("hello"))
            .build();

        List<LlmDelta> deltas = provider.stream(req).toList();
        assertTrue(deltas.stream().anyMatch(d ->
            d instanceof LlmDelta.Text t && t.text().equals("Hi there!")));
    }

    @Test
    void qwenProvider_retriesOn429() throws IOException {
        int[] calls = {0};
        QwenProvider provider = new QwenProvider(body -> {
            calls[0]++;
            if (calls[0] < 2) throw new QwenProvider.SseTransport.HttpStatusException(429, "rate limit");
            return new BufferedReader(new StringReader(
                "data: {\"choices\":[{\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1}}\ndata: [DONE]\n"));
        });

        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(LlmMessage.user("hi"))
            .build();

        List<LlmDelta> deltas = provider.stream(req).toList();
        assertTrue(deltas.stream().anyMatch(d -> d instanceof LlmDelta.Text));
        assertEquals(2, calls[0]);
    }
}
