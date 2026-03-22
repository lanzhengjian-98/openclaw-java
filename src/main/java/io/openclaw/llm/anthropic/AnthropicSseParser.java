package io.openclaw.llm.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.openclaw.llm.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses the Server-Sent Events stream from the Anthropic Messages API into
 * a list of {@link LlmDelta} objects.
 *
 * <p>SSE line format: {@code data: <json>}
 *
 * <p>Always emits exactly one {@link LlmDelta.Stop} as the last element.
 * Unknown event types are silently skipped.
 */
final class AnthropicSseParser {

    private static final Logger log    = LoggerFactory.getLogger(AnthropicSseParser.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AnthropicSseParser() {}

    /**
     * Reads SSE lines from {@code reader} and returns an ordered list of deltas.
     *
     * @param reader the SSE response body (line-oriented)
     * @return list ending with exactly one {@link LlmDelta.Stop}
     * @throws IOException if reading fails
     */
    static List<LlmDelta> parse(BufferedReader reader) throws IOException {
        List<LlmDelta>         deltas          = new ArrayList<>();
        Map<Integer, String>   indexToCallId   = new HashMap<>(); // block index → tool call ID
        int    inputTokens  = 0;
        int    outputTokens = 0;
        StopReason stopReason = StopReason.END_TURN;

        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).strip();
            if (data.equals("[DONE]") || data.isBlank()) continue;

            JsonNode event;
            try {
                event = MAPPER.readTree(data);
            } catch (Exception e) {
                log.warn("Skipping unparseable SSE event: {}", data);
                continue;
            }

            String type = event.path("type").asText();
            switch (type) {

                case "message_start" -> {
                    JsonNode usage = event.path("message").path("usage");
                    inputTokens = usage.path("input_tokens").asInt(0);
                }

                case "content_block_start" -> {
                    JsonNode block = event.path("content_block");
                    if ("tool_use".equals(block.path("type").asText())) {
                        int    index  = event.path("index").asInt();
                        String callId = block.path("id").asText();
                        String name   = block.path("name").asText();
                        indexToCallId.put(index, callId);
                        deltas.add(new LlmDelta.ToolCallStart(callId, name));
                    }
                }

                case "content_block_delta" -> {
                    JsonNode delta = event.path("delta");
                    String deltaType = delta.path("type").asText();
                    if ("text_delta".equals(deltaType)) {
                        deltas.add(new LlmDelta.Text(delta.path("text").asText()));
                    } else if ("input_json_delta".equals(deltaType)) {
                        int    index      = event.path("index").asInt();
                        String callId     = indexToCallId.getOrDefault(index, "unknown");
                        String partialJson = delta.path("partial_json").asText();
                        deltas.add(new LlmDelta.ToolCallInput(callId, partialJson));
                    }
                }

                case "message_delta" -> {
                    JsonNode deltaNode = event.path("delta");
                    String reason = deltaNode.path("stop_reason").asText("");
                    stopReason = mapStopReason(reason);
                    outputTokens = event.path("usage").path("output_tokens").asInt(0);
                }

                case "message_stop" ->
                    deltas.add(new LlmDelta.Stop(stopReason, new LlmUsage(inputTokens, outputTokens)));

                default -> log.trace("Ignoring SSE event type: {}", type);
            }
        }

        // Ensure there is always a Stop delta
        boolean hasStop = deltas.stream().anyMatch(d -> d instanceof LlmDelta.Stop);
        if (!hasStop) {
            deltas.add(new LlmDelta.Stop(stopReason, new LlmUsage(inputTokens, outputTokens)));
        }

        return List.copyOf(deltas);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static StopReason mapStopReason(String raw) {
        return switch (raw) {
            case "tool_use"       -> StopReason.TOOL_USE;
            case "max_tokens"     -> StopReason.MAX_TOKENS;
            case "stop_sequence"  -> StopReason.STOP_SEQUENCE;
            default               -> StopReason.END_TURN;
        };
    }
}
