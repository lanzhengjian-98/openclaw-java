package io.openclaw.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages two types of persistent memory files in {@code <memoryDir>}:
 *
 * <ul>
 *   <li>{@code MEMORY.md} — structured index of long-term facts and preferences</li>
 *   <li>{@code YYYY-MM-DD.md} — per-day chronological log of observations</li>
 * </ul>
 *
 * <p>All writes are append-only except {@link #replaceIndex(String)}.
 * Operations are synchronised per-store instance (not across processes).
 */
public class MemoryStore {

    private static final Logger log = LoggerFactory.getLogger(MemoryStore.class);

    static final String INDEX_FILE = "MEMORY.md";

    private final Path memoryDir;

    /** Default: {@code ~/.openclaw/memory/}. */
    public MemoryStore() {
        this(Path.of(System.getProperty("user.home"), ".openclaw", "memory"));
    }

    public MemoryStore(Path memoryDir) {
        this.memoryDir = memoryDir;
    }

    // -------------------------------------------------------------------------
    // Writes
    // -------------------------------------------------------------------------

    /**
     * Appends a bullet-point entry to today's daily log.
     *
     * @param content the text to record (may be multi-line)
     * @throws IOException on I/O failure
     */
    public synchronized void appendDaily(String content) throws IOException {
        ensureDir();
        Path file = dailyFile(LocalDate.now());
        String entry = "- " + content.strip() + "\n";
        Files.writeString(file, entry,
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Appends free-form text to {@code MEMORY.md}.
     *
     * @throws IOException on I/O failure
     */
    public synchronized void appendIndex(String content) throws IOException {
        ensureDir();
        Files.writeString(indexFile(), content.strip() + "\n",
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Overwrites {@code MEMORY.md} with {@code content}.
     *
     * @throws IOException on I/O failure
     */
    public synchronized void replaceIndex(String content) throws IOException {
        ensureDir();
        Files.writeString(indexFile(), content,
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    // -------------------------------------------------------------------------
    // Reads
    // -------------------------------------------------------------------------

    /**
     * Returns the full content of {@code MEMORY.md}, or an empty string if it
     * does not exist.
     *
     * @throws IOException on I/O failure
     */
    public String readIndex() throws IOException {
        Path f = indexFile();
        return Files.exists(f) ? Files.readString(f) : "";
    }

    /**
     * Returns the content of a specific day's log, or an empty string if the
     * file does not exist.
     *
     * @throws IOException on I/O failure
     */
    public String readDailyLog(LocalDate date) throws IOException {
        Path f = dailyFile(date);
        return Files.exists(f) ? Files.readString(f) : "";
    }

    /**
     * Returns the combined content of the most recent {@code days} daily logs,
     * ordered oldest-first.
     *
     * @throws IOException on I/O failure
     */
    public String readRecentLogs(int days) throws IOException {
        LocalDate today = LocalDate.now();
        StringBuilder sb = new StringBuilder();
        for (int i = days - 1; i >= 0; i--) {
            String content = readDailyLog(today.minusDays(i));
            if (!content.isBlank()) {
                sb.append(content);
            }
        }
        return sb.toString();
    }

    /**
     * Returns the dates (ascending) for which a daily log file exists.
     *
     * @throws IOException on I/O failure
     */
    public List<LocalDate> listLogDates() throws IOException {
        if (!Files.isDirectory(memoryDir)) return List.of();

        List<LocalDate> dates = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(memoryDir, "????-??-??.md")) {
            for (Path file : stream) {
                String name = file.getFileName().toString().replace(".md", "");
                try {
                    dates.add(LocalDate.parse(name));
                } catch (Exception ignored) {}
            }
        }
        Collections.sort(dates);
        return List.copyOf(dates);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    Path indexFile() { return memoryDir.resolve(INDEX_FILE); }
    Path dailyFile(LocalDate date) { return memoryDir.resolve(date + ".md"); }
    Path getMemoryDir() { return memoryDir; }

    private void ensureDir() throws IOException {
        Files.createDirectories(memoryDir);
    }
}
