package io.openclaw.tool.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.agent.ToolExecutor.ToolResult;
import io.openclaw.llm.ToolDefinition;
import io.openclaw.tool.ToolHandler;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Reads the contents of a file from the local filesystem.
 *
 * <p>Input schema:
 * <pre>
 * {
 *   "path":      "/absolute/or/relative/path",  // required
 *   "max_lines": 500                             // optional, default 500
 * }
 * </pre>
 */
public class ReadFileTool implements ToolHandler {

    private static final int     DEFAULT_MAX_LINES = 500;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public ToolDefinition definition() {
        ObjectNode schema = MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("path").put("type", "string").put("description", "Path to the file");
        props.putObject("max_lines").put("type", "integer")
            .put("description", "Maximum lines to read (default 500)");
        schema.putArray("required").add("path");
        return new ToolDefinition("read_file", "Read the contents of a file", schema);
    }

    @Override
    public ToolResult execute(JsonNode input) {
        if (input == null || !input.hasNonNull("path")) {
            return ToolResult.error("Missing required parameter: path");
        }
        String pathStr  = input.get("path").asText();
        int    maxLines = input.hasNonNull("max_lines")
            ? input.get("max_lines").asInt(DEFAULT_MAX_LINES)
            : DEFAULT_MAX_LINES;

        try {
            Path path = Path.of(pathStr);
            if (!Files.exists(path)) {
                return ToolResult.error("File not found: " + pathStr);
            }
            if (Files.isDirectory(path)) {
                return ToolResult.error("Path is a directory: " + pathStr);
            }

            List<String> lines = Files.readAllLines(path);
            boolean truncated = lines.size() > maxLines;
            String content = lines.stream()
                .limit(maxLines)
                .collect(Collectors.joining("\n"));

            return ToolResult.ok(truncated
                ? content + "\n... [truncated at " + maxLines + " lines]"
                : content);

        } catch (Exception e) {
            return ToolResult.error("Failed to read file: " + e.getMessage());
        }
    }
}
