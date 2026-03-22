package io.openclaw.tool.builtin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.agent.ToolExecutor.ToolResult;
import io.openclaw.llm.ToolDefinition;
import io.openclaw.tool.ToolHandler;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Executes a shell command and returns stdout + stderr.
 *
 * <p>Input schema:
 * <pre>
 * {
 *   "command":    "ls -la",   // required
 *   "timeout_ms": 10000       // optional, default 10 000 ms
 * }
 * </pre>
 */
public class BashTool implements ToolHandler {

    private static final int    DEFAULT_TIMEOUT_MS = 10_000;
    private static final int    MAX_OUTPUT_CHARS   = 20_000;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public ToolDefinition definition() {
        ObjectNode schema = MAPPER.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("command").put("type", "string")
            .put("description", "Shell command to execute");
        props.putObject("timeout_ms").put("type", "integer")
            .put("description", "Timeout in milliseconds (default 10000)");
        schema.putArray("required").add("command");
        return new ToolDefinition("bash", "Execute a shell command", schema);
    }

    @Override
    public ToolResult execute(JsonNode input) {
        if (input == null || !input.hasNonNull("command")) {
            return ToolResult.error("Missing required parameter: command");
        }
        String command   = input.get("command").asText();
        int    timeoutMs = input.hasNonNull("timeout_ms")
            ? input.get("timeout_ms").asInt(DEFAULT_TIMEOUT_MS)
            : DEFAULT_TIMEOUT_MS;

        try {
            List<String> shell = isWindows()
                ? List.of("cmd.exe", "/c", command)
                : List.of("/bin/sh", "-c", command);

            Process process = new ProcessBuilder(shell)
                .redirectErrorStream(true)
                .start();

            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                return ToolResult.error("Command timed out after " + timeoutMs + "ms: " + command);
            }

            String output;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                output = reader.lines().collect(Collectors.joining("\n"));
            }

            if (output.length() > MAX_OUTPUT_CHARS) {
                output = output.substring(0, MAX_OUTPUT_CHARS) + "\n... [output truncated]";
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                return ToolResult.error("Exit code " + exitCode + ":\n" + output);
            }
            return ToolResult.ok(output.isEmpty() ? "(no output)" : output);

        } catch (Exception e) {
            return ToolResult.error("Failed to execute command: " + e.getMessage());
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
