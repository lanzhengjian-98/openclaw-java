package io.openclaw.agent;

/** Receives events emitted by {@link AgentRuntime} during a turn. */
@FunctionalInterface
public interface AgentEventListener {
    void onEvent(AgentEvent event);
}
