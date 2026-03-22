package io.openclaw.tool.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.agent.ToolExecutor.ToolResult;
import io.openclaw.llm.ToolDefinition;
import io.openclaw.tool.ToolHandler;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;

/**
 * Appends a note to the agent's daily memory log.
 *
 * <p>Files are written to {@code <memoryDir>/YYYY-MM-DD.md} (one file per day).
 *
 * <p>Input schema:
 * <pre>
 * {
 *   "content": "User prefers dark mode"   // required
 * }
 * </pre>
 */
public class MemorySaveTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Path memoryDir;

    /** Default constructor — writes to {@code ~/.openclaw/memory/}. */
    public MemorySaveTool() {
        this(Path.of(System.getProperty("user.home"), ".openclaw", "memory"));
    }

    /** Constructor for testing — accepts custom memory directory. */
    public MemorySaveTool(Path memoryDir) {
        this.memoryDir = memoryDir;
    }

    @Override
    public ToolDefinition definition() {
        ObjectNode schema = MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("content").put("type", "string")
            .put("description", "The memory note to save");
        schema.putArray("required").add("content");
        return new ToolDefinition("memory_save",
            "Save a note to the agent's persistent memory log", schema);
    }

    @Override
    public ToolResult execute(JsonNode input) {
        if (input == null || !input.hasNonNull("content")) {
            return ToolResult.error("Missing required parameter: content");
        }
        String content = input.get("content").asText().strip();
        if (content.isBlank()) {
            return ToolResult.error("content must not be blank");
        }

        try {
            Files.createDirectories(memoryDir);
            String today    = LocalDate.now().toString();
            Path   logFile  = memoryDir.resolve(today + ".md");
            String entry    = "- " + content + "\n";

            Files.writeString(logFile, entry,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);

            return ToolResult.ok("Saved memory entry to " + logFile.getFileName());

        } catch (Exception e) {
            return ToolResult.error("Failed to save memory: " + e.getMessage());
        }
    }
}
