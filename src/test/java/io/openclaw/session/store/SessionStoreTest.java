package io.openclaw.session.store;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.openclaw.session.SessionKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SessionStoreTest {

    @TempDir
    Path tempDir;

    private SessionStore store;
    private SessionKey   key;

    @BeforeEach
    void setUp() {
        store = new SessionStore(tempDir);
        key   = SessionKey.main("test-agent");
    }

    // -------------------------------------------------------------------------
    // Basic append / readAll
    // -------------------------------------------------------------------------

    @Test
    void appendAndReadAll() throws Exception {
        store.append(key, new SessionCreatedRecord(key.toKeyString()));
        store.append(key, new UserMessageRecord("hello", "user-1"));

        List<SessionRecord> records = store.readAll(key);
        assertEquals(2, records.size());
        assertInstanceOf(SessionCreatedRecord.class, records.get(0));
        assertInstanceOf(UserMessageRecord.class,    records.get(1));
    }

    @Test
    void readAllOnMissingFileReturnsEmpty() throws Exception {
        assertTrue(store.readAll(key).isEmpty());
    }

    @Test
    void appendCreatesFileAndDirectories() throws Exception {
        assertFalse(store.exists(key));
        store.append(key, new SessionCreatedRecord(key.toKeyString()));
        assertTrue(store.exists(key));
    }

    // -------------------------------------------------------------------------
    // readLast
    // -------------------------------------------------------------------------

    @Test
    void readLastReturnsLastN() throws Exception {
        for (int i = 0; i < 5; i++) {
            store.append(key, new UserMessageRecord("msg-" + i, "user"));
        }
        List<SessionRecord> last3 = store.readLast(key, 3);
        assertEquals(3, last3.size());
        assertEquals("msg-2", ((UserMessageRecord) last3.get(0)).getContent());
        assertEquals("msg-4", ((UserMessageRecord) last3.get(2)).getContent());
    }

    @Test
    void readLastWhenFewerThanNReturnsAll() throws Exception {
        store.append(key, new UserMessageRecord("only-one", "user"));
        List<SessionRecord> result = store.readLast(key, 10);
        assertEquals(1, result.size());
    }

    @Test
    void readLastZeroReturnsEmpty() throws Exception {
        store.append(key, new UserMessageRecord("msg", "user"));
        assertTrue(store.readLast(key, 0).isEmpty());
    }

    // -------------------------------------------------------------------------
    // delete
    // -------------------------------------------------------------------------

    @Test
    void deleteRemovesFile() throws Exception {
        store.append(key, new SessionCreatedRecord(key.toKeyString()));
        assertTrue(store.exists(key));

        store.delete(key);
        assertFalse(store.exists(key));
        assertTrue(store.readAll(key).isEmpty());
    }

    @Test
    void deleteOnNonExistentFileIsNoOp() {
        assertDoesNotThrow(() -> store.delete(key));
    }

    // -------------------------------------------------------------------------
    // Round-trip serialisation for all record types
    // -------------------------------------------------------------------------

    @Test
    void roundTripSessionCreated() throws Exception {
        store.append(key, new SessionCreatedRecord(key.toKeyString()));
        SessionCreatedRecord r = (SessionCreatedRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_SESSION_CREATED, r.getType());
        assertEquals(key.toKeyString(), r.getKey());
    }

    @Test
    void roundTripUserMessage() throws Exception {
        store.append(key, new UserMessageRecord("Hello, world!", "uid-42"));
        UserMessageRecord r = (UserMessageRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_USER_MSG, r.getType());
        assertEquals("Hello, world!", r.getContent());
        assertEquals("uid-42",        r.getSenderId());
    }

    @Test
    void roundTripAssistantMessage() throws Exception {
        store.append(key, new AssistantMessageRecord("Sure!", 100, 20));
        AssistantMessageRecord r = (AssistantMessageRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_ASSISTANT_MSG, r.getType());
        assertEquals("Sure!", r.getContent());
        assertEquals(100,     r.getInputTokens());
        assertEquals(20,      r.getOutputTokens());
    }

    @Test
    void roundTripToolCall() throws Exception {
        var input = JsonNodeFactory.instance.objectNode().put("path", "/tmp/foo");
        store.append(key, new ToolCallRecord("call-1", "read_file", input));
        ToolCallRecord r = (ToolCallRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_TOOL_CALL, r.getType());
        assertEquals("call-1",    r.getCallId());
        assertEquals("read_file", r.getToolName());
        assertEquals("/tmp/foo",  r.getInput().get("path").asText());
    }

    @Test
    void roundTripToolResult() throws Exception {
        var output = JsonNodeFactory.instance.textNode("file contents here");
        store.append(key, new ToolResultRecord("call-1", false, output));
        ToolResultRecord r = (ToolResultRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_TOOL_RESULT, r.getType());
        assertEquals("call-1",             r.getCallId());
        assertFalse(r.isError());
        assertEquals("file contents here", r.getOutput().asText());
    }

    @Test
    void roundTripCompaction() throws Exception {
        Instant upTo = Instant.now();
        store.append(key, new CompactionRecord(upTo, "Summary text", 5));
        CompactionRecord r = (CompactionRecord) store.readAll(key).get(0);
        assertEquals(SessionRecord.TYPE_COMPACTION, r.getType());
        assertEquals("Summary text", r.getSummary());
        assertEquals(5,              r.getTurnCount());
        assertEquals(upTo,           r.getUpToTs());
    }

    // -------------------------------------------------------------------------
    // File naming
    // -------------------------------------------------------------------------

    @Test
    void fileNameReplacesColonsWithUnderscores() {
        SessionKey dmKey = SessionKey.dm("bot", "tg", "user1");
        Path file = store.fileFor(dmKey);
        assertFalse(file.getFileName().toString().contains(":"),
            "JSONL filename must not contain colons");
        assertTrue(file.getFileName().toString().endsWith(".jsonl"));
    }

    @Test
    void differentKeysHaveDifferentFiles() {
        Path f1 = store.fileFor(SessionKey.main("agent-1"));
        Path f2 = store.fileFor(SessionKey.main("agent-2"));
        assertNotEquals(f1, f2);
    }

    // -------------------------------------------------------------------------
    // Multiple sessions are independent
    // -------------------------------------------------------------------------

    @Test
    void twoSessionsAreStoredIndependently() throws Exception {
        SessionKey key2 = SessionKey.cron("job-1");
        store.append(key,  new UserMessageRecord("from main", "u1"));
        store.append(key2, new SessionCreatedRecord(key2.toKeyString()));

        assertEquals(1, store.readAll(key).size());
        assertEquals(1, store.readAll(key2).size());
        assertInstanceOf(UserMessageRecord.class,    store.readAll(key).get(0));
        assertInstanceOf(SessionCreatedRecord.class, store.readAll(key2).get(0));
    }
}
