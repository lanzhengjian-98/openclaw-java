package io.openclaw.skill;

import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.gateway.handlers.SkillsListHandler;
import io.openclaw.protocol.FrameCodec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillSystemTest {

    @TempDir Path skillsDir;

    private static final String DEMO_MD = """
        ---
        name: demo
        description: A demo skill
        ---
        ## Demo
        This is the demo body.
        """;

    private static final String GATED_MD = """
        ---
        name: gated
        description: Requires nonexistent binary
        bins:
          - __nonexistent_binary_xyz__
        ---
        Body.
        """;

    // =========================================================================
    // SkillGate
    // =========================================================================

    @Test
    void emptyGateAlwaysPasses() {
        SkillMeta meta = SkillParser.parse(DEMO_MD);
        assertTrue(SkillGate.canLoad(meta));
    }

    @Test
    void missingBinBlocksSkill() {
        SkillMeta meta = SkillParser.parse(GATED_MD);
        assertFalse(SkillGate.canLoad(meta));
    }

    @Test
    void currentOsMatchesItself() {
        String current = SkillGate.currentOs();
        assertTrue(SkillGate.checkOs(List.of(current)));
    }

    @Test
    void emptyOsListPasses() {
        assertTrue(SkillGate.checkOs(List.of()));
    }

    @Test
    void unmatchedOsBlocks() {
        assertFalse(SkillGate.checkOs(List.of("__unlikely_os_name__")));
    }

    @Test
    void missingEnvVarBlocks() {
        assertFalse(SkillGate.checkEnv(List.of("__DEFINITELY_NOT_SET_12345__")));
    }

    @Test
    void emptyEnvListPasses() {
        assertTrue(SkillGate.checkEnv(List.of()));
    }

    // =========================================================================
    // SkillLoader
    // =========================================================================

    @Test
    void loaderLoadsValidSkillFiles() throws Exception {
        Files.writeString(skillsDir.resolve("demo.md"), DEMO_MD);

        List<LoadedSkill> skills = SkillLoader.loadFrom(skillsDir, 2);
        assertEquals(1, skills.size());
        assertEquals("demo", skills.get(0).meta().name());
    }

    @Test
    void loaderSkipsGatedSkills() throws Exception {
        Files.writeString(skillsDir.resolve("gated.md"), GATED_MD);

        List<LoadedSkill> skills = SkillLoader.loadFrom(skillsDir, 2);
        assertTrue(skills.isEmpty());
    }

    @Test
    void loaderSkipsMalformedFiles() throws Exception {
        Files.writeString(skillsDir.resolve("bad.md"), "no frontmatter here");

        List<LoadedSkill> skills = SkillLoader.loadFrom(skillsDir, 2);
        assertTrue(skills.isEmpty());
    }

    @Test
    void loaderIgnoresNonMdFiles() throws Exception {
        Files.writeString(skillsDir.resolve("demo.md"), DEMO_MD);
        Files.writeString(skillsDir.resolve("readme.txt"), "ignored");

        List<LoadedSkill> skills = SkillLoader.loadFrom(skillsDir, 2);
        assertEquals(1, skills.size());
    }

    @Test
    void loaderOnNonExistentDirReturnsEmpty() {
        Path missing = skillsDir.resolve("does-not-exist");
        assertTrue(SkillLoader.loadFrom(missing, 1).isEmpty());
    }

    // =========================================================================
    // LoadedSkill.promptSnippet
    // =========================================================================

    @Test
    void promptSnippetContainsNameAndDescription() throws Exception {
        Files.writeString(skillsDir.resolve("demo.md"), DEMO_MD);
        LoadedSkill skill = SkillLoader.loadFrom(skillsDir, 1).get(0);

        String snippet = skill.promptSnippet();
        assertTrue(snippet.contains("demo"));
        assertTrue(snippet.contains("A demo skill"));
    }

    @Test
    void promptSnippetContainsBody() throws Exception {
        Files.writeString(skillsDir.resolve("demo.md"), DEMO_MD);
        LoadedSkill skill = SkillLoader.loadFrom(skillsDir, 1).get(0);

        assertTrue(skill.promptSnippet().contains("demo body"));
    }

    // =========================================================================
    // SkillRegistry
    // =========================================================================

    @Test
    void registryHigherPriorityWins() throws Exception {
        String lowPriMd  = "---\nname: comp\ndescription: low\n---\nLow body.\n";
        String highPriMd = "---\nname: comp\ndescription: high\n---\nHigh body.\n";

        Path dir1 = skillsDir.resolve("d1"); Files.createDirectories(dir1);
        Path dir2 = skillsDir.resolve("d2"); Files.createDirectories(dir2);
        Files.writeString(dir1.resolve("comp.md"), lowPriMd);
        Files.writeString(dir2.resolve("comp.md"), highPriMd);

        SkillRegistry registry = new SkillRegistry(null);
        registry.addAll(SkillLoader.loadFrom(dir1, 1));
        registry.addAll(SkillLoader.loadFrom(dir2, 3)); // higher priority

        LoadedSkill loaded = registry.getMarkdownSkill("comp");
        assertEquals("high", loaded.meta().description());
    }

    @Test
    void registryLowerPriorityDoesNotOverride() throws Exception {
        String firstMd  = "---\nname: x\ndescription: first\n---\n";
        String secondMd = "---\nname: x\ndescription: second\n---\n";

        Path d1 = skillsDir.resolve("p1"); Files.createDirectories(d1);
        Path d2 = skillsDir.resolve("p2"); Files.createDirectories(d2);
        Files.writeString(d1.resolve("x.md"), firstMd);
        Files.writeString(d2.resolve("x.md"), secondMd);

        SkillRegistry registry = new SkillRegistry(null);
        registry.addAll(SkillLoader.loadFrom(d1, 3)); // higher priority first
        registry.addAll(SkillLoader.loadFrom(d2, 1)); // lower priority second — should not win

        assertEquals("first", registry.getMarkdownSkill("x").meta().description());
    }

    @Test
    void getSkillSnippetsReturnsAllSnippets() throws Exception {
        String s1 = "---\nname: a\ndescription: Alpha\n---\nBody A.\n";
        String s2 = "---\nname: b\ndescription: Beta\n---\nBody B.\n";
        Files.writeString(skillsDir.resolve("a.md"), s1);
        Files.writeString(skillsDir.resolve("b.md"), s2);

        SkillRegistry registry = new SkillRegistry(null);
        registry.addAll(SkillLoader.loadFrom(skillsDir, 1));

        List<String> snippets = registry.getSkillSnippets();
        assertEquals(2, snippets.size());
    }

    // =========================================================================
    // skills.list RPC handler
    // =========================================================================

    @Test
    void skillsListHandlerReturnsLoadedSkills() throws Exception {
        Files.writeString(skillsDir.resolve("demo.md"), DEMO_MD);

        SkillRegistry registry = new SkillRegistry(null);
        registry.addAll(SkillLoader.loadFrom(skillsDir, 1));

        SkillsListHandler handler = new SkillsListHandler(registry);
        Object raw = handler.handle(null, null);
        JsonNode result = FrameCodec.mapper().valueToTree(raw);

        assertEquals(1, result.get("count").asInt());
        assertEquals("demo", result.get("skills").get(0).get("name").asText());
        assertEquals("A demo skill", result.get("skills").get(0).get("description").asText());
    }

    @Test
    void skillsListHandlerReturnsZeroWhenEmpty() {
        SkillRegistry registry = new SkillRegistry(null);
        SkillsListHandler handler = new SkillsListHandler(registry);
        Object raw = handler.handle(null, null);
        JsonNode result = FrameCodec.mapper().valueToTree(raw);
        assertEquals(0, result.get("count").asInt());
    }
}
