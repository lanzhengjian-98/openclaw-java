package io.openclaw.channel.telegram;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TelegramMarkdownFormatterTest {

    // -------------------------------------------------------------------------
    // escape()
    // -------------------------------------------------------------------------

    @Test
    void escape_null_returnsEmpty() {
        assertEquals("", TelegramMarkdownFormatter.escape(null));
    }

    @Test
    void escape_plainText_unchanged() {
        assertEquals("hello world", TelegramMarkdownFormatter.escape("hello world"));
    }

    @Test
    void escape_specialChars_backslashEscaped() {
        String raw = "price: $5.00 (50% off) [see here]!";
        String escaped = TelegramMarkdownFormatter.escape(raw);
        assertTrue(escaped.contains("\\("));
        assertTrue(escaped.contains("\\)"));
        assertTrue(escaped.contains("\\["));
        assertTrue(escaped.contains("\\]"));
        assertTrue(escaped.contains("\\."));
        assertTrue(escaped.contains("\\!"));
    }

    @Test
    void escape_underscore_isEscaped() {
        assertEquals("\\_italic\\_", TelegramMarkdownFormatter.escape("_italic_"));
    }

    @Test
    void escape_asterisk_isEscaped() {
        assertEquals("\\*\\*bold\\*\\*", TelegramMarkdownFormatter.escape("**bold**"));
    }

    // -------------------------------------------------------------------------
    // chunk()
    // -------------------------------------------------------------------------

    @Test
    void chunk_shortText_returnsSingleElement() {
        List<String> result = TelegramMarkdownFormatter.chunk("hello");
        assertEquals(1, result.size());
        assertEquals("hello", result.get(0));
    }

    @Test
    void chunk_null_returnsSingleEmpty() {
        List<String> result = TelegramMarkdownFormatter.chunk(null);
        assertEquals(1, result.size());
        assertEquals("", result.get(0));
    }

    @Test
    void chunk_exactLimit_singleChunk() {
        String text = "a".repeat(TelegramMarkdownFormatter.MAX_MESSAGE_LENGTH);
        assertEquals(1, TelegramMarkdownFormatter.chunk(text).size());
    }

    @Test
    void chunk_overLimit_splitIntoMultiple() {
        String text = "a".repeat(100);
        List<String> parts = TelegramMarkdownFormatter.chunk(text, 40);
        assertTrue(parts.size() > 1);
        assertEquals(text, String.join("", parts));
    }

    @Test
    void chunk_prefersNewlineBoundary() {
        // \n is at position 45 in a 50-char window → first chunk should not contain 'b'
        String text = "a".repeat(45) + "\n" + "b".repeat(45);
        List<String> parts = TelegramMarkdownFormatter.chunk(text, 50);
        assertFalse(parts.get(0).contains("b"));
        assertFalse(parts.get(1).contains("a"));
    }

    @Test
    void chunk_eachPartWithinLimit() {
        String text = "word ".repeat(2000); // ~10 000 chars
        List<String> parts = TelegramMarkdownFormatter.chunk(text);
        for (String part : parts) {
            assertTrue(part.length() <= TelegramMarkdownFormatter.MAX_MESSAGE_LENGTH,
                "chunk length " + part.length() + " exceeds limit");
        }
        assertTrue(parts.stream().mapToInt(String::length).sum() > 0);
    }

    @Test
    void chunk_paragraphBoundaryPreferredOverNewline() {
        // \n\n at position 40, single \n later — double-newline should be preferred
        String text = "a".repeat(40) + "\n\n" + "b".repeat(5) + "\n" + "c".repeat(40);
        List<String> parts = TelegramMarkdownFormatter.chunk(text, 50);
        assertEquals("a".repeat(40), parts.get(0).trim());
    }
}
