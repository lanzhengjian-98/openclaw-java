package io.openclaw.llm.anthropic;

import io.openclaw.llm.*;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnthropicSseParserTest {

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static List<LlmDelta> parse(String sse) throws Exception {
        return AnthropicSseParser.parse(new BufferedReader(new StringReader(sse)));
    }

    /** Builds a minimal Anthropic SSE stream for a text reply. */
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

    /** Builds a minimal SSE stream for a tool-use reply. */
    private static String toolSse(String callId, String toolName, String partialJson) {
        return """
            data: {"type":"message_start","message":{"id":"msg-2","usage":{"input_tokens":30}}}

            data: {"type":"content_block_start","index":0,"content_block":{"type":"tool_use","id":"%s","name":"%s","input":{}}}

            data: {"type":"content_block_delta","index":0,"delta":{"type":"input_json_delta","partial_json":"%s"}}

            data: {"type":"content_block_stop","index":0}

            data: {"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":15}}

            data: {"type":"message_stop"}
            """.formatted(callId, toolName, partialJson);
    }

    // -------------------------------------------------------------------------
    // Text reply
    // -------------------------------------------------------------------------

    @Test
    void textReplyEmitsTextAndStop() throws Exception {
        List<LlmDelta> deltas = parse(textSse("Hello!", 10, 5));

        assertEquals(2, deltas.size());
        assertInstanceOf(LlmDelta.Text.class, deltas.get(0));
        assertInstanceOf(LlmDelta.Stop.class, deltas.get(1));
    }

    @Test
    void textContentIsParsed() throws Exception {
        List<LlmDelta> deltas = parse(textSse("World", 10, 5));
        assertEquals("World", ((LlmDelta.Text) deltas.get(0)).text());
    }

    @Test
    void usageIsParsed() throws Exception {
        LlmDelta.Stop stop = (LlmDelta.Stop) parse(textSse("Hi", 42, 7)).getLast();
        assertEquals(42, stop.usage().inputTokens());
        assertEquals(7,  stop.usage().outputTokens());
    }

    @Test
    void textStopReasonIsEndTurn() throws Exception {
        LlmDelta.Stop stop = (LlmDelta.Stop) parse(textSse("Hi", 1, 1)).getLast();
        assertEquals(StopReason.END_TURN, stop.reason());
    }

    // -------------------------------------------------------------------------
    // Tool call reply
    // -------------------------------------------------------------------------

    @Test
    void toolCallEmitsCorrectDeltaSequence() throws Exception {
        List<LlmDelta> deltas = parse(toolSse("call-1", "read_file", "{\\\"path\\\":\\\"/tmp\\\"}"));

        assertInstanceOf(LlmDelta.ToolCallStart.class, deltas.get(0));
        assertInstanceOf(LlmDelta.ToolCallInput.class, deltas.get(1));
        assertInstanceOf(LlmDelta.Stop.class,          deltas.get(2));
    }

    @Test
    void toolCallStartHasCallIdAndName() throws Exception {
        LlmDelta.ToolCallStart start = (LlmDelta.ToolCallStart)
            parse(toolSse("c-99", "bash", "{}")).get(0);

        assertEquals("c-99", start.callId());
        assertEquals("bash", start.toolName());
    }

    @Test
    void toolCallInputCorrelatesCallId() throws Exception {
        List<LlmDelta> deltas = parse(toolSse("my-call", "bash", "{}"));
        LlmDelta.ToolCallInput input = (LlmDelta.ToolCallInput) deltas.get(1);
        assertEquals("my-call", input.callId());
    }

    @Test
    void toolStopReasonIsToolUse() throws Exception {
        LlmDelta.Stop stop = (LlmDelta.Stop)
            parse(toolSse("c", "t", "{}")).getLast();
        assertEquals(StopReason.TOOL_USE, stop.reason());
    }

    // -------------------------------------------------------------------------
    // Edge cases
    // -------------------------------------------------------------------------

    @Test
    void blankLinesAreSkipped() throws Exception {
        String sseWithBlanks = "\n\n" + textSse("hi", 1, 1);
        List<LlmDelta> deltas = parse(sseWithBlanks);
        assertFalse(deltas.isEmpty());
    }

    @Test
    void unknownEventTypesAreSkipped() throws Exception {
        String sse = textSse("ok", 1, 1)
            + "\ndata: {\"type\":\"ping\"}\n";
        List<LlmDelta> deltas = parse(sse);
        // Should still have exactly Text + Stop
        assertEquals(2, deltas.size());
    }

    @Test
    void emptyStreamProducesOnlyStop() throws Exception {
        List<LlmDelta> deltas = parse("");
        assertEquals(1, deltas.size());
        assertInstanceOf(LlmDelta.Stop.class, deltas.get(0));
    }

    @Test
    void doneMarkerIsIgnored() throws Exception {
        String sse = textSse("hi", 1, 1) + "\ndata: [DONE]\n";
        List<LlmDelta> deltas = parse(sse);
        // [DONE] must not cause a second Stop
        long stopCount = deltas.stream().filter(d -> d instanceof LlmDelta.Stop).count();
        assertEquals(1, stopCount);
    }
}
