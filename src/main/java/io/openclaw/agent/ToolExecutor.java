package io.openclaw.agent;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Executes a named tool with the given input and returns the result.
 *
 * <p>Implementations are provided by the Tool Execution Framework (F11).
 * This interface lives in the agent package so that {@link AgentRuntime}
 * can depend on it without a circular dependency.
 */
public interface ToolExecutor {

    /**
     * Executes the named tool.
     *
     * @param toolName the tool's identifier (e.g. {@code "bash"})
     * @param input    the JSON input arguments
     * @return the result; never {@code null}
     */
    ToolResult execute(String toolName, JsonNode input);

    // -------------------------------------------------------------------------
    // Result type
    // -------------------------------------------------------------------------

    /**
     * The outcome of a tool execution.
     *
     * @param isError {@code true} if execution failed
     * @param output  result text (or error description on failure)
     */
    record ToolResult(boolean isError, String output) {

        public static ToolResult ok(String output)    { return new ToolResult(false, output); }
        public static ToolResult error(String message){ return new ToolResult(true,  message); }
    }

    // -------------------------------------------------------------------------
    // No-op implementation (for tests without real tools)
    // -------------------------------------------------------------------------

    /** Returns a stub executor that echoes the tool name back as the result. */
    static ToolExecutor noOp() {
        return (toolName, input) -> ToolResult.ok("[no-op: " + toolName + "]");
    }
}
