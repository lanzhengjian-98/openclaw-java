package io.openclaw.channel.telegram;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Utility for preparing text to be sent via Telegram.
 *
 * <p>Responsibilities:
 * <ol>
 *   <li>Escape special characters for Telegram's MarkdownV2 parse mode.</li>
 *   <li>Split long messages into chunks that respect Telegram's 4096-character limit.</li>
 * </ol>
 *
 * <p>Chunking tries to split on paragraph boundaries (blank lines), then on
 * newlines, then on spaces, and falls back to a hard split only when no
 * natural break is found within the window.
 */
public final class TelegramMarkdownFormatter {

    /** Telegram's hard cap for a single sendMessage call. */
    public static final int MAX_MESSAGE_LENGTH = 4096;

    /**
     * Characters that must be escaped in MarkdownV2 outside of code spans/blocks.
     * Source: https://core.telegram.org/bots/api#markdownv2-style
     */
    private static final Pattern SPECIAL_CHARS =
        Pattern.compile("([_*\\[\\]()~`>#+\\-=|{}.!\\\\])");

    private TelegramMarkdownFormatter() {}

    // -------------------------------------------------------------------------
    // Escaping
    // -------------------------------------------------------------------------

    /**
     * Escapes a plain-text string for use with Telegram MarkdownV2 parse mode.
     * All special characters are backslash-escaped.
     *
     * @param text raw text (not yet escaped)
     * @return MarkdownV2-safe string
     */
    public static String escape(String text) {
        if (text == null || text.isEmpty()) return "";
        return SPECIAL_CHARS.matcher(text).replaceAll("\\\\$1");
    }

    // -------------------------------------------------------------------------
    // Chunking
    // -------------------------------------------------------------------------

    /**
     * Splits {@code text} into chunks each no longer than {@link #MAX_MESSAGE_LENGTH}.
     *
     * <p>The input is expected to be already-escaped MarkdownV2 text (or plain
     * text if parse mode is not used). The split heuristic:
     * <ol>
     *   <li>Paragraph boundary (blank line) within the last 20 % of the window</li>
     *   <li>Last newline within the last 20 % of the window</li>
     *   <li>Last space within the last 20 % of the window</li>
     *   <li>Hard split at exactly {@code MAX_MESSAGE_LENGTH}</li>
     * </ol>
     *
     * @param text message text (may contain newlines)
     * @return ordered list of chunks; never empty
     */
    public static List<String> chunk(String text) {
        return chunk(text, MAX_MESSAGE_LENGTH);
    }

    /** Same as {@link #chunk(String)} but with a configurable limit (for testing). */
    static List<String> chunk(String text, int limit) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            result.add("");
            return result;
        }

        int start = 0;
        while (start < text.length()) {
            int remaining = text.length() - start;
            if (remaining <= limit) {
                result.add(text.substring(start));
                break;
            }

            int end = findSplitPoint(text, start, start + limit);
            result.add(text.substring(start, end));
            start = end;
            // skip any leading newlines/spaces at the new start
            while (start < text.length() && text.charAt(start) == '\n') start++;
        }
        return result;
    }

    /**
     * Finds the best character index at which to split, within [start, hardEnd].
     */
    private static int findSplitPoint(String text, int start, int hardEnd) {
        int window = hardEnd - start;
        int searchFrom = start + (window * 4 / 5);  // last 20% of the window

        // 1. Paragraph boundary (double newline)
        int idx = lastIndexOf(text, "\n\n", searchFrom, hardEnd);
        if (idx > start) return idx;

        // 2. Single newline
        idx = lastIndexOf(text, "\n", searchFrom, hardEnd);
        if (idx > start) return idx;

        // 3. Space
        idx = lastIndexOfChar(text, ' ', searchFrom, hardEnd);
        if (idx > start) return idx + 1;  // include the space in the preceding chunk

        // 4. Hard split
        return hardEnd;
    }

    private static int lastIndexOf(String text, String sub, int from, int to) {
        int idx = -1;
        int pos = from;
        while ((pos = text.indexOf(sub, pos)) != -1 && pos < to) {
            idx = pos;
            pos++;
        }
        return idx;
    }

    private static int lastIndexOfChar(String text, char c, int from, int to) {
        for (int i = Math.min(to - 1, text.length() - 1); i >= from; i--) {
            if (text.charAt(i) == c) return i;
        }
        return -1;
    }
}
