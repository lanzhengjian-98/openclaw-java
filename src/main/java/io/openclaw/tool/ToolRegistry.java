package io.openclaw.tool;

import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.agent.ToolExecutor;
import io.openclaw.llm.ToolDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Holds named {@link ToolHandler} instances and implements {@link ToolExecutor}
 * by dispatching calls to the appropriate handler after applying {@link ToolPolicy}.
 */
public class ToolRegistry implements ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final Map<String, ToolHandler> handlers = new LinkedHashMap<>();
    private final ToolPolicy policy;

    public ToolRegistry() {
        this(ToolPolicy.allowAll());
    }

    public ToolRegistry(ToolPolicy policy) {
        this.policy = policy;
    }

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------

    /** Registers a tool handler. Replaces any existing handler with the same name. */
    public void register(ToolHandler handler) {
        String name = handler.definition().name();
        handlers.put(name, handler);
        log.debug("Registered tool: {}", name);
    }

    /** Registers multiple handlers at once. */
    public void registerAll(Collection<ToolHandler> handlers) {
        handlers.forEach(this::register);
    }

    // -------------------------------------------------------------------------
    // ToolExecutor
    // -------------------------------------------------------------------------

    @Override
    public ToolResult execute(String toolName, JsonNode input) {
        if (!policy.isAllowed(toolName)) {
            return ToolResult.error("Tool not allowed by policy: " + toolName);
        }
        ToolHandler handler = handlers.get(toolName);
        if (handler == null) {
            return ToolResult.error("Unknown tool: " + toolName);
        }
        try {
            return handler.execute(input);
        } catch (Exception e) {
            log.warn("Tool '{}' threw an unexpected exception", toolName, e);
            return ToolResult.error("Tool execution error: " + e.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Inspection
    // -------------------------------------------------------------------------

    /** Returns the {@link ToolDefinition}s for all registered (and allowed) tools. */
    public List<ToolDefinition> getToolDefinitions() {
        return handlers.entrySet().stream()
            .filter(e -> policy.isAllowed(e.getKey()))
            .map(e -> e.getValue().definition())
            .toList();
    }

    /** Returns the names of all registered tools. */
    public Set<String> getToolNames() {
        return Collections.unmodifiableSet(handlers.keySet());
    }

    public int size() { return handlers.size(); }
}
