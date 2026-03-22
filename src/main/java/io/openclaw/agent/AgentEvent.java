package io.openclaw.agent;

import io.openclaw.llm.LlmUsage;

/**
 * Events emitted by {@link AgentRuntime} during a turn.
 *
 * <p>Consumers (e.g. channel reply dispatchers) subscribe via {@link AgentEventListener}
 * and forward events to the appropriate output channel.
 *
 * <p>Guaranteed ordering within a turn:
 * <ol>
 *   <li>{@link TurnStarted}</li>
 *   <li>Zero or more {@link TextDelta}, {@link ToolCallStarted}, {@link ToolCallCompleted}</li>
 *   <li>Exactly one of {@link TurnCompleted} or {@link TurnFailed}</li>
 * </ol>
 */
public sealed interface AgentEvent
        permits AgentEvent.TurnStarted,
                AgentEvent.TextDelta,
                AgentEvent.ToolCallStarted,
                AgentEvent.ToolCallCompleted,
                AgentEvent.TurnCompleted,
                AgentEvent.TurnFailed {

    /** A new agent turn has begun. */
    record TurnStarted(String sessionKey) implements AgentEvent {}

    /** Streaming text chunk from the assistant. */
    record TextDelta(String text) implements AgentEvent {}

    /** The assistant requested a tool invocation. */
    record ToolCallStarted(String callId, String toolName) implements AgentEvent {}

    /** A tool invocation finished. */
    record ToolCallCompleted(String callId, boolean isError, String output) implements AgentEvent {}

    /** Turn finished successfully. */
    record TurnCompleted(LlmUsage totalUsage) implements AgentEvent {}

    /** Turn could not complete. */
    record TurnFailed(String errorCode, String message) implements AgentEvent {}
}
