package io.openclaw.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Provides keyword search and memory-snippet generation over a {@link MemoryStore}.
 *
 * <p>Search strategy:
 * <ol>
 *   <li>Tokenise the query into lowercase words (stop-words ignored).</li>
 *   <li>Scan {@code MEMORY.md} and the most recent {@value #SEARCH_DAYS} daily logs.</li>
 *   <li>Return lines that contain any query token.</li>
 * </ol>
 *
 * <p>{@link #buildSnippet} constructs a compact memory context for the system prompt:
 * it always includes {@code MEMORY.md} and appends relevant daily-log matches up to
 * {@code maxChars}.
 */
public class MemoryEngine {

    private static final Logger log = LoggerFactory.getLogger(MemoryEngine.class);

    static final int SEARCH_DAYS   = 30;
    static final int DEFAULT_MAX   = 2_000;

    private static final Set<String> STOP_WORDS = Set.of(
        "a", "an", "the", "is", "are", "was", "were", "be", "been",
        "i", "you", "he", "she", "it", "we", "they", "what", "how",
        "and", "or", "but", "in", "on", "at", "to", "for", "of", "with"
    );

    private final MemoryStore store;

    public MemoryEngine(MemoryStore store) {
        this.store = store;
    }

    // -------------------------------------------------------------------------
    // Search
    // -------------------------------------------------------------------------

    /**
     * Returns lines from memory files that match any keyword in {@code query}.
     * Results are ordered: index lines first, then daily log lines (recent first).
     *
     * @param query free-text search query
     * @return matching lines; empty list if nothing found or on I/O error
     */
    public List<String> search(String query) {
        Set<String> tokens = tokenise(query);
        if (tokens.isEmpty()) return List.of();

        List<String> results = new ArrayList<>();
        try {
            // Search index
            for (String line : lines(store.readIndex())) {
                if (matchesAny(line, tokens)) results.add(line);
            }

            // Search recent daily logs (newest first)
            LocalDate today = LocalDate.now();
            for (int i = 0; i < SEARCH_DAYS; i++) {
                String log = store.readDailyLog(today.minusDays(i));
                for (String line : lines(log)) {
                    if (matchesAny(line, tokens)) results.add(line);
                }
            }
        } catch (IOException e) {
            log.warn("Error reading memory during search: {}", e.getMessage());
        }
        return List.copyOf(results);
    }

    // -------------------------------------------------------------------------
    // Snippet for system prompt
    // -------------------------------------------------------------------------

    /**
     * Builds a condensed memory context string suitable for injection into the
     * system prompt.
     *
     * <p>Always includes the full {@code MEMORY.md}; then appends keyword-matched
     * daily log lines until {@code maxChars} is reached.
     *
     * @param query    query to find relevant daily log entries (may be null/blank)
     * @param maxChars maximum character budget for the whole snippet
     * @return memory context string; empty string if no memories exist
     */
    public String buildSnippet(String query, int maxChars) {
        StringBuilder sb = new StringBuilder();
        try {
            String index = store.readIndex();
            if (!index.isBlank()) {
                sb.append(index.strip());
            }

            if (query != null && !query.isBlank() && sb.length() < maxChars) {
                Set<String> tokens = tokenise(query);
                LocalDate today = LocalDate.now();
                for (int i = 0; i < SEARCH_DAYS && sb.length() < maxChars; i++) {
                    String dayLog = store.readDailyLog(today.minusDays(i));
                    for (String line : lines(dayLog)) {
                        if (matchesAny(line, tokens)) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(line);
                            if (sb.length() >= maxChars) break;
                        }
                    }
                }
            }
        } catch (IOException e) {
            log.warn("Error building memory snippet: {}", e.getMessage());
        }

        String result = sb.toString().strip();
        return result.length() > maxChars ? result.substring(0, maxChars) : result;
    }

    /** Convenience overload using {@link #DEFAULT_MAX}. */
    public String buildSnippet(String query) {
        return buildSnippet(query, DEFAULT_MAX);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static Set<String> tokenise(String query) {
        if (query == null || query.isBlank()) return Set.of();
        return Arrays.stream(query.toLowerCase().split("[^\\w]+"))
            .filter(t -> t.length() > 1 && !STOP_WORDS.contains(t))
            .collect(Collectors.toSet());
    }

    private static boolean matchesAny(String line, Set<String> tokens) {
        String lower = line.toLowerCase();
        return tokens.stream().anyMatch(lower::contains);
    }

    private static List<String> lines(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.stream(text.split("\n"))
            .map(String::strip)
            .filter(l -> !l.isBlank())
            .toList();
    }
}
