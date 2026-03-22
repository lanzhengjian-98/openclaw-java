package io.openclaw.tool;

import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.agent.ToolExecutor;
import io.openclaw.llm.ToolDefinition;

/**
 * A single named tool that can be invoked by the agent.
 *
 * <p>Implementations are registered with {@link ToolRegistry} and advertised
 * to the LLM via their {@link #definition()}.
 */
public interface ToolHandler {

    /** Declares the tool's name, description, and input schema for the LLM. */
    ToolDefinition definition();

    /**
     * Executes the tool with the given JSON input.
     *
     * <p>Implementations must <em>not</em> throw — wrap all errors in
     * {@link ToolExecutor.ToolResult#error(String)}.
     *
     * @param input JSON arguments (may be {@code null} or empty object)
     * @return execution result; never {@code null}
     */
    ToolExecutor.ToolResult execute(JsonNode input);
}
