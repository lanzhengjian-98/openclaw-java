package io.openclaw.channel.telegram;

import io.openclaw.channel.telegram.model.TelegramUpdate;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class TelegramApiClientTest {

    // -------------------------------------------------------------------------
    // getUpdates
    // -------------------------------------------------------------------------

    @Test
    void getUpdates_parsesUpdatesSuccessfully() throws IOException {
        String json = """
            {
              "ok": true,
              "result": [
                {
                  "update_id": 100,
                  "message": {
                    "message_id": 1,
                    "from": {"id": 42, "username": "alice", "first_name": "Alice"},
                    "chat": {"id": 42, "type": "private"},
                    "text": "Hello",
                    "date": 1700000000
                  }
                },
                {
                  "update_id": 101,
                  "message": {
                    "message_id": 2,
                    "from": {"id": 42, "username": "alice", "first_name": "Alice"},
                    "chat": {"id": 42, "type": "private"},
                    "text": "World",
                    "date": 1700000001
                  }
                }
              ]
            }""";

        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> json);
        List<TelegramUpdate> updates = client.getUpdates(0, 30);

        assertEquals(2, updates.size());
        assertEquals(100L, updates.get(0).updateId());
        assertEquals("Hello", updates.get(0).message().text());
        assertEquals("alice", updates.get(0).message().from().username());
        assertEquals(101L, updates.get(1).updateId());
    }

    @Test
    void getUpdates_emptyResult_returnsEmptyList() throws IOException {
        String json = "{\"ok\":true,\"result\":[]}";
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> json);
        assertTrue(client.getUpdates(0, 30).isEmpty());
    }

    @Test
    void getUpdates_apiError_throwsIOException() {
        String json = "{\"ok\":false,\"description\":\"Unauthorized\"}";
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> json);
        IOException ex = assertThrows(IOException.class, () -> client.getUpdates(0, 30));
        assertTrue(ex.getMessage().contains("Unauthorized"));
    }

    @Test
    void getUpdates_sendsCorrectOffset() throws IOException {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> {
            capturedBody.set(body);
            return "{\"ok\":true,\"result\":[]}";
        });
        client.getUpdates(999, 30);
        assertTrue(capturedBody.get().contains("\"offset\":999"));
    }

    @Test
    void getUpdates_buildsCorrectUrl() throws IOException {
        AtomicReference<String> capturedUrl = new AtomicReference<>();
        TelegramApiClient client = new TelegramApiClient("mytoken123", (url, body) -> {
            capturedUrl.set(url);
            return "{\"ok\":true,\"result\":[]}";
        });
        client.getUpdates(0, 0);
        assertEquals(TelegramApiClient.BASE_URL + "mytoken123/getUpdates", capturedUrl.get());
    }

    // -------------------------------------------------------------------------
    // sendMessage
    // -------------------------------------------------------------------------

    @Test
    void sendMessage_successResponse_doesNotThrow() {
        String json = "{\"ok\":true,\"result\":{}}";
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> json);
        assertDoesNotThrow(() -> client.sendMessage(12345L, "hi"));
    }

    @Test
    void sendMessage_apiError_throwsIOException() {
        String json = "{\"ok\":false,\"description\":\"chat not found\"}";
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> json);
        IOException ex = assertThrows(IOException.class, () -> client.sendMessage(1L, "hi"));
        assertTrue(ex.getMessage().contains("chat not found"));
    }

    @Test
    void sendMessage_withParseMode_includesItInBody() throws IOException {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> {
            capturedBody.set(body);
            return "{\"ok\":true,\"result\":{}}";
        });
        client.sendMessage(1L, "**bold**", "MarkdownV2");
        assertTrue(capturedBody.get().contains("\"parse_mode\":\"MarkdownV2\""));
    }

    @Test
    void sendMessage_nullParseMode_doesNotIncludeParseModeField() throws IOException {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        TelegramApiClient client = new TelegramApiClient("tok", (url, body) -> {
            capturedBody.set(body);
            return "{\"ok\":true,\"result\":{}}";
        });
        client.sendMessage(1L, "plain", null);
        assertFalse(capturedBody.get().contains("parse_mode"));
    }
}
