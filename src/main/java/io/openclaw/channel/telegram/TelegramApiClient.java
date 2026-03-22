package io.openclaw.channel.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.openclaw.channel.telegram.model.TelegramUpdate;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Thin OkHttp wrapper around the Telegram Bot API.
 *
 * <p>All methods throw {@link IOException} on network or API error.
 * An injectable {@link ApiTransport} allows test doubles without making real HTTP calls.
 */
public class TelegramApiClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramApiClient.class);
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    static final String BASE_URL = "https://api.telegram.org/bot";

    @FunctionalInterface
    public interface ApiTransport {
        String post(String url, String jsonBody) throws IOException;
    }

    private final String       botToken;
    private final ApiTransport transport;

    /** Production constructor — uses real OkHttp. */
    public TelegramApiClient(String botToken) {
        this.botToken  = botToken;
        OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)   // > long-poll timeout
            .build();
        this.transport = (url, body) -> {
            RequestBody rb = RequestBody.create(body, JSON);
            Request req = new Request.Builder().url(url).post(rb).build();
            try (Response resp = client.newCall(req).execute()) {
                if (resp.body() == null) throw new IOException("Empty response body");
                return resp.body().string();
            }
        };
    }

    /** Inject a custom transport (for tests or alternative HTTP clients). */
    public TelegramApiClient(String botToken, ApiTransport transport) {
        this.botToken  = botToken;
        this.transport = transport;
    }

    // -------------------------------------------------------------------------
    // getUpdates (long polling)
    // -------------------------------------------------------------------------

    /**
     * Fetches pending updates starting from {@code offset}.
     *
     * @param offset  ID of the first update to fetch (set to lastId + 1 to acknowledge)
     * @param timeout long-poll timeout in seconds (0 = short poll)
     * @return ordered list of updates; never null
     */
    public List<TelegramUpdate> getUpdates(long offset, int timeout) throws IOException {
        String body = MAPPER.createObjectNode()
            .put("offset",  offset)
            .put("timeout", timeout)
            .put("limit",   100)
            .toString();

        String response = transport.post(apiUrl("getUpdates"), body);
        return parseUpdates(response);
    }

    // -------------------------------------------------------------------------
    // sendMessage
    // -------------------------------------------------------------------------

    /**
     * Sends a plain-text message to {@code chatId}.
     */
    public void sendMessage(long chatId, String text) throws IOException {
        sendMessage(chatId, text, null);
    }

    /**
     * Sends a message with optional parse mode ({@code "MarkdownV2"} or {@code "HTML"}).
     */
    public void sendMessage(long chatId, String text, String parseMode) throws IOException {
        var node = MAPPER.createObjectNode()
            .put("chat_id", chatId)
            .put("text",    text);
        if (parseMode != null && !parseMode.isBlank()) {
            node.put("parse_mode", parseMode);
        }
        String response = transport.post(apiUrl("sendMessage"), node.toString());
        JsonNode result = MAPPER.readTree(response);
        if (!result.path("ok").asBoolean()) {
            throw new IOException("Telegram sendMessage failed: "
                + result.path("description").asText());
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private String apiUrl(String method) {
        return BASE_URL + botToken + "/" + method;
    }

    private static List<TelegramUpdate> parseUpdates(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);
        if (!root.path("ok").asBoolean()) {
            throw new IOException("Telegram API error: " + root.path("description").asText());
        }
        List<TelegramUpdate> updates = new ArrayList<>();
        for (JsonNode node : root.path("result")) {
            updates.add(MAPPER.treeToValue(node, TelegramUpdate.class));
        }
        return updates;
    }
}
