package io.openclaw.session.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.openclaw.session.SessionKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Appends {@link SessionRecord} objects to per-session JSONL files and reads them back.
 *
 * <p>File layout: {@code <baseDir>/<safe-key>.jsonl}
 * where the safe key replaces {@code :} with {@code _} to produce a valid filename.
 *
 * <p>Concurrent appends to the <em>same</em> session are serialised via a per-key lock.
 * Reads acquire the same lock so they always see a consistent view.
 */
public class SessionStore {

    private static final Logger log = LoggerFactory.getLogger(SessionStore.class);

    private static final ObjectMapper MAPPER = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final Path baseDir;

    /** Per-key write locks — created lazily, never removed (low cardinality expected). */
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Construction
    // -------------------------------------------------------------------------

    /**
     * @param baseDir directory under which JSONL files will be stored.
     *                Created on first use if absent.
     */
    public SessionStore(Path baseDir) {
        this.baseDir = baseDir;
    }

    /** Convenience constructor using the default path {@code ~/.openclaw/sessions}. */
    public SessionStore() {
        this(Path.of(System.getProperty("user.home"), ".openclaw", "sessions"));
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Appends a record to the session's JSONL file.
     * Creates the file (and parent directories) if they do not yet exist.
     *
     * @throws IOException on I/O failure
     */
    public void append(SessionKey key, SessionRecord record) throws IOException {
        String line = MAPPER.writeValueAsString(record);
        ReentrantLock lock = lockFor(key);
        lock.lock();
        try {
            Path file = fileFor(key);
            ensureParent(file);
            try (BufferedWriter w = Files.newBufferedWriter(file,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                w.write(line);
                w.newLine();
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Reads all records for the session in append order.
     * Returns an empty list if the file does not exist.
     *
     * @throws IOException on I/O failure
     */
    public List<SessionRecord> readAll(SessionKey key) throws IOException {
        Path file = fileFor(key);
        if (!Files.exists(file)) return Collections.emptyList();

        ReentrantLock lock = lockFor(key);
        lock.lock();
        try (BufferedReader r = Files.newBufferedReader(file)) {
            List<SessionRecord> records = new ArrayList<>();
            String line;
            while ((line = r.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty()) continue;
                try {
                    records.add(MAPPER.readValue(line, SessionRecord.class));
                } catch (Exception e) {
                    log.warn("Skipping unreadable JSONL line in {}: {}", file, e.getMessage());
                }
            }
            return Collections.unmodifiableList(records);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Reads the last {@code n} records for the session.
     * If fewer than {@code n} records exist, returns all of them.
     *
     * @throws IOException on I/O failure
     */
    public List<SessionRecord> readLast(SessionKey key, int n) throws IOException {
        if (n <= 0) return Collections.emptyList();
        List<SessionRecord> all = readAll(key);
        int from = Math.max(0, all.size() - n);
        return all.subList(from, all.size());
    }

    /**
     * Deletes the JSONL file for the session.
     * No-op if the file does not exist.
     *
     * @throws IOException on I/O failure
     */
    public void delete(SessionKey key) throws IOException {
        ReentrantLock lock = lockFor(key);
        lock.lock();
        try {
            Files.deleteIfExists(fileFor(key));
        } finally {
            lock.unlock();
        }
    }

    /** Returns true if a JSONL file exists for the session. */
    public boolean exists(SessionKey key) {
        return Files.exists(fileFor(key));
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    Path fileFor(SessionKey key) {
        String safeKey = key.toKeyString().replace(':', '_');
        return baseDir.resolve(safeKey + ".jsonl");
    }

    private ReentrantLock lockFor(SessionKey key) {
        return locks.computeIfAbsent(key.toKeyString(), k -> new ReentrantLock());
    }

    private static void ensureParent(Path file) throws IOException {
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
    }
}
