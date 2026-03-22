package io.openclaw.tool;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.agent.ToolExecutor;
import io.openclaw.llm.ToolDefinition;
import io.openclaw.tool.builtin.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ToolFrameworkTest {

    @TempDir Path tempDir;

    // =========================================================================
    // ToolPolicy
    // =========================================================================

    @Test
    void allowAllPermitsEverything() {
        ToolPolicy p = ToolPolicy.allowAll();
        assertTrue(p.isAllowed("bash"));
        assertTrue(p.isAllowed("read_file"));
        assertTrue(p.isAllowed("any_tool"));
    }

    @Test
    void allowSpecificToolsBlocksOthers() {
        ToolPolicy p = ToolPolicy.allow("read_file", "write_file");
        assertTrue(p.isAllowed("read_file"));
        assertTrue(p.isAllowed("write_file"));
        assertFalse(p.isAllowed("bash"));
    }

    @Test
    void allowWildcardMatchesPrefix() {
        ToolPolicy p = ToolPolicy.allow("file.*");
        assertTrue(p.isAllowed("file.read"));
        assertTrue(p.isAllowed("file.write"));
        assertFalse(p.isAllowed("bash"));
    }

    @Test
    void denyPatternBlocksMatchingTool() {
        ToolPolicy p = ToolPolicy.denyOnly("bash");
        assertTrue(p.isAllowed("read_file"));
        assertFalse(p.isAllowed("bash"));
    }

    @Test
    void denyTakesPrecedenceOverAllow() {
        ToolPolicy p = ToolPolicy.of(java.util.List.of("*"), java.util.List.of("bash"));
        assertFalse(p.isAllowed("bash"));
        assertTrue(p.isAllowed("read_file"));
    }

    @Test
    void wildcardStarMatchesAll() {
        assertTrue(ToolPolicy.matchesPattern("any_tool", "*"));
    }

    @Test
    void exactMatchWorks() {
        assertTrue(ToolPolicy.matchesPattern("read_file", "read_file"));
        assertFalse(ToolPolicy.matchesPattern("read_file", "write_file"));
    }

    // =========================================================================
    // ToolRegistry
    // =========================================================================

    @Test
    void registryExecutesKnownTool() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(new ReadFileTool());
        // Just check it returns a result (not "Unknown tool")
        ObjectNode input = JsonNodeFactory.instance.objectNode().put("path", "/nonexistent");
        ToolExecutor.ToolResult result = registry.execute("read_file", input);
        assertTrue(result.isError()); // file not found, but tool was reached
        assertTrue(result.output().contains("not found") || result.output().contains("Failed"));
    }

    @Test
    void registryReturnsErrorForUnknownTool() {
        ToolRegistry registry = new ToolRegistry();
        ToolExecutor.ToolResult result = registry.execute("no_such_tool", null);
        assertTrue(result.isError());
        assertTrue(result.output().contains("Unknown tool"));
    }

    @Test
    void registryRespectsPolicy() {
        ToolPolicy policy = ToolPolicy.denyOnly("bash");
        ToolRegistry registry = new ToolRegistry(policy);
        registry.register(new BashTool());

        ToolExecutor.ToolResult result = registry.execute("bash",
            JsonNodeFactory.instance.objectNode().put("command", "echo hi"));
        assertTrue(result.isError());
        assertTrue(result.output().contains("not allowed"));
    }

    @Test
    void getToolDefinitionsReturnsAllRegistered() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(new ReadFileTool());
        registry.register(new WriteFileTool());
        assertEquals(2, registry.getToolDefinitions().size());
    }

    @Test
    void getToolDefinitionsFiltersBlockedTools() {
        ToolPolicy policy = ToolPolicy.denyOnly("bash");
        ToolRegistry registry = new ToolRegistry(policy);
        registry.register(new ReadFileTool());
        registry.register(new BashTool());
        // bash is denied → only read_file advertised
        assertEquals(1, registry.getToolDefinitions().size());
        assertEquals("read_file", registry.getToolDefinitions().get(0).name());
    }

    // =========================================================================
    // ReadFileTool
    // =========================================================================

    @Test
    void readFileReturnsContent() throws Exception {
        Path file = tempDir.resolve("test.txt");
        Files.writeString(file, "Hello, file!");

        ObjectNode input = JsonNodeFactory.instance.objectNode().put("path", file.toString());
        ToolExecutor.ToolResult result = new ReadFileTool().execute(input);
        assertFalse(result.isError());
        assertEquals("Hello, file!", result.output());
    }

    @Test
    void readFileTruncatesAtMaxLines() throws Exception {
        Path file = tempDir.resolve("big.txt");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append("line").append(i).append("\n");
        Files.writeString(file, sb.toString());

        ObjectNode input = JsonNodeFactory.instance.objectNode()
            .put("path", file.toString())
            .put("max_lines", 3);
        ToolExecutor.ToolResult result = new ReadFileTool().execute(input);
        assertFalse(result.isError());
        assertTrue(result.output().contains("truncated"));
    }

    @Test
    void readFileMissingPathReturnsError() {
        ToolExecutor.ToolResult result = new ReadFileTool().execute(null);
        assertTrue(result.isError());
    }

    @Test
    void readFileNotFoundReturnsError() {
        ObjectNode input = JsonNodeFactory.instance.objectNode().put("path", "/no/such/file.txt");
        assertTrue(new ReadFileTool().execute(input).isError());
    }

    // =========================================================================
    // WriteFileTool
    // =========================================================================

    @Test
    void writeFileCreatesFile() throws Exception {
        Path file = tempDir.resolve("out.txt");
        ObjectNode input = JsonNodeFactory.instance.objectNode()
            .put("path", file.toString())
            .put("content", "written!");

        ToolExecutor.ToolResult result = new WriteFileTool().execute(input);
        assertFalse(result.isError());
        assertEquals("written!", Files.readString(file));
    }

    @Test
    void writeFileAppendsWhenFlagSet() throws Exception {
        Path file = tempDir.resolve("append.txt");
        Files.writeString(file, "first\n");

        ObjectNode input = JsonNodeFactory.instance.objectNode()
            .put("path",    file.toString())
            .put("content", "second\n")
            .put("append",  true);

        new WriteFileTool().execute(input);
        String content = Files.readString(file);
        assertTrue(content.contains("first"));
        assertTrue(content.contains("second"));
    }

    @Test
    void writeFileMissingContentReturnsError() {
        ObjectNode input = JsonNodeFactory.instance.objectNode().put("path", "/tmp/x");
        assertTrue(new WriteFileTool().execute(input).isError());
    }

    // =========================================================================
    // BashTool
    // =========================================================================

    @Test
    void bashToolRunsCommand() {
        ObjectNode input = JsonNodeFactory.instance.objectNode()
            .put("command", isWindows() ? "echo hello" : "echo hello");
        ToolExecutor.ToolResult result = new BashTool().execute(input);
        assertFalse(result.isError());
        assertTrue(result.output().contains("hello"));
    }

    @Test
    void bashToolReturnsErrorOnNonZeroExit() {
        String cmd = isWindows() ? "exit /b 1" : "exit 1";
        ObjectNode input = JsonNodeFactory.instance.objectNode().put("command", cmd);
        ToolExecutor.ToolResult result = new BashTool().execute(input);
        assertTrue(result.isError());
    }

    @Test
    void bashToolMissingCommandReturnsError() {
        assertTrue(new BashTool().execute(null).isError());
    }

    // =========================================================================
    // MemorySaveTool
    // =========================================================================

    @Test
    void memorySaveCreatesLogFile() throws Exception {
        MemorySaveTool tool = new MemorySaveTool(tempDir);
        ObjectNode input = JsonNodeFactory.instance.objectNode()
            .put("content", "User prefers dark mode.");

        ToolExecutor.ToolResult result = tool.execute(input);
        assertFalse(result.isError());

        // A daily log file should exist
        assertTrue(Files.list(tempDir).findAny().isPresent());
    }

    @Test
    void memorySaveAppendsMultipleEntries() throws Exception {
        MemorySaveTool tool = new MemorySaveTool(tempDir);
        ObjectNode in1 = JsonNodeFactory.instance.objectNode().put("content", "Note one.");
        ObjectNode in2 = JsonNodeFactory.instance.objectNode().put("content", "Note two.");
        tool.execute(in1);
        tool.execute(in2);

        Path logFile = Files.list(tempDir).findFirst().orElseThrow();
        String content = Files.readString(logFile);
        assertTrue(content.contains("Note one."));
        assertTrue(content.contains("Note two."));
    }

    @Test
    void memorySaveBlankContentReturnsError() {
        MemorySaveTool tool = new MemorySaveTool(tempDir);
        ObjectNode input = JsonNodeFactory.instance.objectNode().put("content", "   ");
        assertTrue(tool.execute(input).isError());
    }

    @Test
    void memorySaveMissingContentReturnsError() {
        assertTrue(new MemorySaveTool(tempDir).execute(null).isError());
    }

    // =========================================================================
    // Tool definitions
    // =========================================================================

    @Test
    void allBuiltInToolsHaveNonBlankNames() {
        for (ToolHandler tool : java.util.List.of(
                new ReadFileTool(), new WriteFileTool(),
                new BashTool(), new MemorySaveTool(tempDir))) {
            ToolDefinition def = tool.definition();
            assertFalse(def.name().isBlank(), "Tool name must not be blank");
            assertFalse(def.description().isBlank(), "Tool description must not be blank");
            assertNotNull(def.inputSchema(), "Tool inputSchema must not be null");
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
