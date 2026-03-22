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

/**
 * Writes content to a file on the local filesystem.
 *
 * <p>Input schema:
 * <pre>
 * {
 *   "path":    "/path/to/file",   // required
 *   "content": "text to write",   // required
 *   "append":  false              // optional, default false (overwrite)
 * }
 * </pre>
 */
public class WriteFileTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public ToolDefinition definition() {
        ObjectNode schema = MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("path").put("type", "string").put("description", "Path to write to");
        props.putObject("content").put("type", "string").put("description", "Content to write");
        props.putObject("append").put("type", "boolean")
            .put("description", "Append to file instead of overwriting (default false)");
        schema.putArray("required").add("path").add("content");
        return new ToolDefinition("write_file", "Write content to a file", schema);
    }

    @Override
    public ToolResult execute(JsonNode input) {
        if (input == null) return ToolResult.error("Missing input");
        if (!input.hasNonNull("path"))    return ToolResult.error("Missing required parameter: path");
        if (!input.hasNonNull("content")) return ToolResult.error("Missing required parameter: content");

        String  pathStr = input.get("path").asText();
        String  content = input.get("content").asText();
        boolean append  = input.hasNonNull("append") && input.get("append").asBoolean();

        try {
            Path path = Path.of(pathStr);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            if (append) {
                Files.writeString(path, content,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } else {
                Files.writeString(path, content,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }

            long bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            return ToolResult.ok("Written " + bytes + " bytes to " + pathStr);

        } catch (Exception e) {
            return ToolResult.error("Failed to write file: " + e.getMessage());
        }
    }
}
