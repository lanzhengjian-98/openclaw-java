package io.openclaw.memory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MemoryEngineTest {

    @TempDir Path memDir;

    private MemoryStore  store;
    private MemoryEngine engine;

    @BeforeEach
    void setUp() {
        store  = new MemoryStore(memDir);
        engine = new MemoryEngine(store);
    }

    // =========================================================================
    // MemoryStore — writes / reads
    // =========================================================================

    @Test
    void appendDailyCreatesLogFile() throws Exception {
        store.appendDaily("User prefers dark mode.");
        assertFalse(store.readDailyLog(LocalDate.now()).isBlank());
    }

    @Test
    void appendDailyFormatsAsBulletPoint() throws Exception {
        store.appendDaily("note one");
        String content = store.readDailyLog(LocalDate.now());
        assertTrue(content.startsWith("- "));
    }

    @Test
    void appendDailyAccumulatesEntries() throws Exception {
        store.appendDaily("first");
        store.appendDaily("second");
        String content = store.readDailyLog(LocalDate.now());
        assertTrue(content.contains("first"));
        assertTrue(content.contains("second"));
    }

    @Test
    void appendIndexWritesToMemoryMd() throws Exception {
        store.appendIndex("## User\nLikes dark mode.");
        assertTrue(store.readIndex().contains("Likes dark mode."));
    }

    @Test
    void replaceIndexOverwrites() throws Exception {
        store.appendIndex("old content");
        store.replaceIndex("new content");
        String idx = store.readIndex();
        assertFalse(idx.contains("old content"));
        assertTrue(idx.contains("new content"));
    }

    @Test
    void readIndexReturnsEmptyWhenMissing() throws Exception {
        assertEquals("", store.readIndex());
    }

    @Test
    void readDailyLogReturnsEmptyWhenMissing() throws Exception {
        assertEquals("", store.readDailyLog(LocalDate.of(2000, 1, 1)));
    }

    @Test
    void readRecentLogsSpansMultipleDays() throws Exception {
        LocalDate today = LocalDate.now();
        // Directly write to yesterday's file
        Files.writeString(store.dailyFile(today.minusDays(1)), "- yesterday\n");
        Files.writeString(store.dailyFile(today),              "- today\n");

        String recent = store.readRecentLogs(2);
        assertTrue(recent.contains("yesterday"));
        assertTrue(recent.contains("today"));
    }

    @Test
    void listLogDatesReturnsExistingDates() throws Exception {
        LocalDate d1 = LocalDate.of(2026, 1, 1);
        LocalDate d2 = LocalDate.of(2026, 1, 2);
        Files.writeString(store.dailyFile(d1), "entry\n");
        Files.writeString(store.dailyFile(d2), "entry\n");

        List<LocalDate> dates = store.listLogDates();
        assertTrue(dates.contains(d1));
        assertTrue(dates.contains(d2));
        assertEquals(dates, dates.stream().sorted().toList()); // ascending
    }

    @Test
    void listLogDatesEmptyWhenNoFiles() throws Exception {
        assertTrue(store.listLogDates().isEmpty());
    }

    // =========================================================================
    // MemoryEngine — search
    // =========================================================================

    @Test
    void searchFindsMatchInIndex() throws Exception {
        store.appendIndex("User prefers dark mode.");
        List<String> results = engine.search("dark mode");
        assertFalse(results.isEmpty());
        assertTrue(results.get(0).contains("dark mode"));
    }

    @Test
    void searchFindsMatchInDailyLog() throws Exception {
        store.appendDaily("Met Alice today.");
        List<String> results = engine.search("alice");
        assertFalse(results.isEmpty());
    }

    @Test
    void searchIsCaseInsensitive() throws Exception {
        store.appendIndex("User likes COFFEE.");
        assertFalse(engine.search("coffee").isEmpty());
    }

    @Test
    void searchReturnsEmptyForNoMatches() throws Exception {
        store.appendIndex("User likes tea.");
        assertTrue(engine.search("quantum physics xyz").isEmpty());
    }

    @Test
    void searchIgnoresStopWords() throws Exception {
        // "the" is a stop word — should produce no tokens → empty result
        store.appendIndex("the the the");
        // Query of only stop words → no tokens → no results
        assertTrue(engine.search("the a an").isEmpty());
    }

    @Test
    void searchReturnsEmptyOnBlankQuery() throws Exception {
        store.appendIndex("some content");
        assertTrue(engine.search("").isEmpty());
        assertTrue(engine.search("  ").isEmpty());
    }

    // =========================================================================
    // MemoryEngine — buildSnippet
    // =========================================================================

    @Test
    void buildSnippetIncludesIndexContent() throws Exception {
        store.appendIndex("## User\nName: Alice\nRole: Engineer");
        String snippet = engine.buildSnippet("alice");
        assertTrue(snippet.contains("Alice"));
    }

    @Test
    void buildSnippetIncludesRelevantDailyEntries() throws Exception {
        store.appendIndex("short index");
        store.appendDaily("Alice joined today.");
        String snippet = engine.buildSnippet("alice");
        assertTrue(snippet.contains("Alice joined"));
    }

    @Test
    void buildSnippetRespectsMaxChars() throws Exception {
        store.appendIndex("x".repeat(500));
        String snippet = engine.buildSnippet("query", 100);
        assertTrue(snippet.length() <= 100);
    }

    @Test
    void buildSnippetEmptyWhenNoMemory() throws Exception {
        assertEquals("", engine.buildSnippet("anything"));
    }

    @Test
    void buildSnippetConvenienceOverloadUsesDefaultMax() throws Exception {
        store.appendIndex("some memory");
        String snippet = engine.buildSnippet("memory");
        assertNotNull(snippet);
        assertTrue(snippet.length() <= MemoryEngine.DEFAULT_MAX);
    }
}
