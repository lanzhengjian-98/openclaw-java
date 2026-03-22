package io.openclaw.router;

import io.openclaw.agent.AgentEvent;
import io.openclaw.agent.AgentEventListener;
import io.openclaw.channel.telegram.TelegramApiClient;
import io.openclaw.channel.telegram.TelegramMarkdownFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;

/**
 * Converts {@link AgentEvent}s emitted during a turn into Telegram messages.
 *
 * <p>Strategy:
 * <ul>
 *   <li>{@link AgentEvent.TextDelta} — accumulated into a buffer.</li>
 *   <li>{@link AgentEvent.TurnCompleted} — flush the buffer: escape the text for
 *       MarkdownV2, split into ≤4096-char chunks, and call
 *       {@link TelegramApiClient#sendMessage} for each chunk.</li>
 *   <li>{@link AgentEvent.TurnFailed} — send a plain error notice.</li>
 *   <li>All other events ({@link AgentEvent.TurnStarted},
 *       {@link AgentEvent.ToolCallStarted}, {@link AgentEvent.ToolCallCompleted})
 *       are silently ignored — no intermediate Telegram messages are sent.</li>
 * </ul>
 *
 * <p>One instance is created per turn (not shared across turns).
 */
public class AgentReplyDispatcher implements AgentEventListener {

    private static final Logger log = LoggerFactory.getLogger(AgentReplyDispatcher.class);

    private final TelegramApiClient apiClient;
    private final long              chatId;
    private final StringBuilder     textBuffer = new StringBuilder();

    public AgentReplyDispatcher(TelegramApiClient apiClient, long chatId) {
        this.apiClient = apiClient;
        this.chatId    = chatId;
    }

    // -------------------------------------------------------------------------
    // AgentEventListener
    // -------------------------------------------------------------------------

    @Override
    public void onEvent(AgentEvent event) {
        switch (event) {
            case AgentEvent.TextDelta td ->
                textBuffer.append(td.text());

            case AgentEvent.TurnCompleted ignored ->
                flush();

            case AgentEvent.TurnFailed tf ->
                sendPlain("⚠ " + tf.errorCode() + ": " + tf.message());

            default -> { /* TurnStarted, ToolCallStarted, ToolCallCompleted — no-op */ }
        }
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    private void flush() {
        String text = textBuffer.toString().trim();
        if (text.isEmpty()) return;

        String escaped = TelegramMarkdownFormatter.escape(text);
        List<String> chunks = TelegramMarkdownFormatter.chunk(escaped);

        for (String chunk : chunks) {
            try {
                apiClient.sendMessage(chatId, chunk, "MarkdownV2");
            } catch (IOException e) {
                log.warn("Failed to send MarkdownV2 chunk to chat {}: {} — retrying as plain text",
                    chatId, e.getMessage());
                // Fallback: send unescaped plain text so the user gets something
                sendPlain(text);
                return;
            }
        }
    }

    private void sendPlain(String text) {
        List<String> chunks = TelegramMarkdownFormatter.chunk(text);
        for (String chunk : chunks) {
            try {
                apiClient.sendMessage(chatId, chunk);
            } catch (IOException e) {
                log.error("Failed to send plain-text reply to chat {}: {}", chatId, e.getMessage());
            }
        }
    }
}
