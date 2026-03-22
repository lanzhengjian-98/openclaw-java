package io.openclaw.llm;

/**
 * A single streaming event emitted by an {@link LlmProvider}.
 *
 * <p>Consumers collect deltas in order to reconstruct the full response:
 * <ol>
 *   <li>Zero or more {@link Text} deltas accumulate the reply text.</li>
 *   <li>A {@link ToolCallStart} followed by zero or more {@link ToolCallInput}
 *       deltas describe a tool invocation.</li>
 *   <li>A final {@link Stop} delta signals end-of-stream with usage stats.</li>
 * </ol>
 */
public sealed interface LlmDelta
        permits LlmDelta.Text, LlmDelta.ToolCallStart, LlmDelta.ToolCallInput, LlmDelta.Stop {

    /** Incremental text chunk of the assistant's reply. */
    record Text(String text) implements LlmDelta {}

    /** The assistant is about to invoke a tool. */
    record ToolCallStart(String callId, String toolName) implements LlmDelta {}

    /** Incremental JSON fragment of the tool's input arguments. */
    record ToolCallInput(String callId, String jsonFragment) implements LlmDelta {}

    /** Stream finished; carries the stop reason and final token usage. */
    record Stop(StopReason reason, LlmUsage usage) implements LlmDelta {}
}
