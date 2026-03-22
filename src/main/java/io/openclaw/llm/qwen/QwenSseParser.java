package io.openclaw.llm.qwen;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.openclaw.llm.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.*;

/**
 * Parses an OpenAI-compatible Server-Sent Events stream (as returned by Qwen DashScope)
 * into a list of {@link LlmDelta}s.
 *
 * <p>SSE event format:
 * <pre>
 * data: {"choices":[{"delta":{"content":"hello"},"finish_reason":null}]}
 * data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_xxx","function":{"name":"fn","arguments":""}}]},"finish_reason":null}]}
 * data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":5}}
 * data: [DONE]
 * </pre>
 *
 * <p>Mapping to {@link LlmDelta}:
 * <ul>
 *   <li>{@code delta.content} non-empty → {@link LlmDelta.Text}</li>
 *   <li>{@code delta.tool_calls[i]} with id+name → {@link LlmDelta.ToolCallStart}</li>
 *   <li>{@code delta.tool_calls[i].function.arguments} → {@link LlmDelta.ToolCallInput}</li>
 *   <li>{@code finish_reason} present → {@link LlmDelta.Stop}</li>
 * </ul>
 */
final class QwenSseParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private QwenSseParser() {}

    /**
     * Reads and parses the full SSE stream from {@code reader}.
     *
     * @return ordered list of deltas; always ends with a {@link LlmDelta.Stop} delta
     * @throws IOException on stream read errors
     */
    static List<LlmDelta> parse(BufferedReader reader) throws IOException {
        List<LlmDelta>     deltas    = new ArrayList<>();
        // Track pending tool calls by index to handle multi-chunk argument streaming
        Map<Integer, String> callIds = new LinkedHashMap<>();
        int inputTokens  = 0;
        int outputTokens = 0;
        StopReason stopReason = StopReason.END_TURN;

        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.startsWith("data: ")) continue;
            String data = line.substring(6).trim();
            if ("[DONE]".equals(data)) break;

            JsonNode chunk;
            try {
                chunk = MAPPER.readTree(data);
            } catch (Exception e) {
                continue;  // skip malformed lines
            }

            // Usage (may appear in the final chunk)
            JsonNode usageNode = chunk.path("usage");
            if (!usageNode.isMissingNode()) {
                inputTokens  = usageNode.path("prompt_tokens").asInt(inputTokens);
                outputTokens = usageNode.path("completion_tokens").asInt(outputTokens);
            }

            JsonNode choices = chunk.path("choices");
            if (!choices.isArray() || choices.isEmpty()) continue;
            JsonNode choice = choices.get(0);

            // finish_reason
            JsonNode finishNode = choice.path("finish_reason");
            if (!finishNode.isNull() && !finishNode.isMissingNode()) {
                stopReason = mapStopReason(finishNode.asText());
            }

            JsonNode delta = choice.path("delta");
            if (delta.isMissingNode()) continue;

            // Text content
            JsonNode contentNode = delta.path("content");
            if (!contentNode.isNull() && !contentNode.isMissingNode()) {
                String text = contentNode.asText("");
                if (!text.isEmpty()) {
                    deltas.add(new LlmDelta.Text(text));
                }
            }

            // Tool calls
            JsonNode toolCallsNode = delta.path("tool_calls");
            if (toolCallsNode.isArray()) {
                for (JsonNode tc : toolCallsNode) {
                    int index = tc.path("index").asInt(0);

                    // New tool call (has id + name)
                    String callId = tc.path("id").asText(null);
                    if (callId != null && !callId.isBlank()) {
                        String name = tc.path("function").path("name").asText("");
                        callIds.put(index, callId);
                        deltas.add(new LlmDelta.ToolCallStart(callId, name));
                    }

                    // Argument fragment
                    JsonNode argsNode = tc.path("function").path("arguments");
                    if (!argsNode.isMissingNode() && !argsNode.isNull()) {
                        String fragment = argsNode.asText("");
                        if (!fragment.isEmpty()) {
                            String id = callIds.getOrDefault(index, "unknown-" + index);
                            deltas.add(new LlmDelta.ToolCallInput(id, fragment));
                        }
                    }
                }
            }
        }

        // Always terminate with a Stop delta
        boolean hasStop = deltas.stream().anyMatch(d -> d instanceof LlmDelta.Stop);
        if (!hasStop) {
            deltas.add(new LlmDelta.Stop(stopReason, new LlmUsage(inputTokens, outputTokens)));
        }
        return deltas;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static StopReason mapStopReason(String reason) {
        return switch (reason) {
            case "stop"        -> StopReason.END_TURN;
            case "tool_calls"  -> StopReason.TOOL_USE;
            case "length"      -> StopReason.MAX_TOKENS;
            default            -> StopReason.END_TURN;
        };
    }
}
