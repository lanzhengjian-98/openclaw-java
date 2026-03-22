package io.openclaw.skill;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SkillParserTest {

    private static final String MINIMAL = """
        ---
        name: demo
        ---
        Body text.
        """;

    private static final String FULL = """
        ---
        name: calendar
        description: Manage calendar events
        bins:
          - gcal
          - python3
        env:
          - GOOGLE_API_KEY
        os:
          - linux
          - macos
        ---
        ## Calendar
        Use this skill to manage events.
        """;

    // -------------------------------------------------------------------------
    // Happy path
    // -------------------------------------------------------------------------

    @Test
    void parsesNameFromMinimalFile() {
        SkillMeta meta = SkillParser.parse(MINIMAL);
        assertEquals("demo", meta.name());
    }

    @Test
    void parsesBodyFromMinimalFile() {
        SkillMeta meta = SkillParser.parse(MINIMAL);
        assertTrue(meta.body().contains("Body text."));
    }

    @Test
    void parsesAllFieldsFromFullFile() {
        SkillMeta meta = SkillParser.parse(FULL);

        assertEquals("calendar",              meta.name());
        assertEquals("Manage calendar events", meta.description());
        assertEquals(2,                        meta.bins().size());
        assertTrue(meta.bins().contains("gcal"));
        assertTrue(meta.bins().contains("python3"));
        assertEquals(1,                        meta.env().size());
        assertEquals("GOOGLE_API_KEY",         meta.env().get(0));
        assertEquals(2,                        meta.os().size());
    }

    @Test
    void bodyContainsMarkdownContent() {
        SkillMeta meta = SkillParser.parse(FULL);
        assertTrue(meta.body().contains("Calendar"));
        assertTrue(meta.body().contains("manage events"));
    }

    @Test
    void emptyListFieldsDefaultToEmpty() {
        SkillMeta meta = SkillParser.parse(MINIMAL);
        assertTrue(meta.bins().isEmpty());
        assertTrue(meta.env().isEmpty());
        assertTrue(meta.os().isEmpty());
    }

    @Test
    void missingDescriptionDefaultsToEmpty() {
        SkillMeta meta = SkillParser.parse(MINIMAL);
        assertEquals("", meta.description());
    }

    @Test
    void inlineBinsListIsParsed() {
        String content = "---\nname: test\nbins: [curl, jq]\n---\n";
        SkillMeta meta = SkillParser.parse(content);
        assertEquals(2, meta.bins().size());
        assertTrue(meta.bins().contains("curl"));
    }

    @Test
    void scalarBinsBecomeSingleElementList() {
        String content = "---\nname: test\nbins: curl\n---\n";
        SkillMeta meta = SkillParser.parse(content);
        assertEquals(1, meta.bins().size());
        assertEquals("curl", meta.bins().get(0));
    }

    @Test
    void leadingWhitespaceBeforeFenceIsIgnored() {
        String content = "  \n---\nname: ws\n---\nbody\n";
        assertEquals("ws", SkillParser.parse(content).name());
    }

    // -------------------------------------------------------------------------
    // Error cases
    // -------------------------------------------------------------------------

    @Test
    void nullContentThrows() {
        assertThrows(IllegalArgumentException.class, () -> SkillParser.parse(null));
    }

    @Test
    void blankContentThrows() {
        assertThrows(IllegalArgumentException.class, () -> SkillParser.parse("  \n  "));
    }

    @Test
    void missingOpeningFenceThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> SkillParser.parse("name: test\nbody"));
    }

    @Test
    void unclosedFrontmatterThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> SkillParser.parse("---\nname: test\n"));
    }

    @Test
    void missingNameFieldThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> SkillParser.parse("---\ndescription: no name\n---\nbody"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankNameThrows(String name) {
        assertThrows(IllegalArgumentException.class,
            () -> SkillParser.parse("---\nname: \"" + name + "\"\n---\nbody"));
    }
}
