package io.openclaw.channel.telegram;

import io.openclaw.channel.telegram.model.TelegramMessage;
import io.openclaw.channel.telegram.model.TelegramUpdate;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TelegramChannelTest {

    // -------------------------------------------------------------------------

    @Test
    void delivers_textMessages_toCallback() throws InterruptedException {
        List<TelegramMessage> received = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(2);

        AtomicInteger calls = new AtomicInteger(0);
        TelegramApiClient.ApiTransport transport = (url, body) -> {
            if (calls.getAndIncrement() == 0) {
                return """
                    {"ok":true,"result":[
                      {"update_id":1,"message":{"message_id":1,"from":{"id":42,"username":"alice","first_name":"Alice"},"chat":{"id":42,"type":"private"},"text":"Hello","date":0}},
                      {"update_id":2,"message":{"message_id":2,"from":{"id":42,"username":"alice","first_name":"Alice"},"chat":{"id":42,"type":"private"},"text":"World","date":0}}
                    ]}""";
            }
            try { Thread.sleep(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "{\"ok\":true,\"result\":[]}";
        };
        TelegramApiClient client = new TelegramApiClient("tok", transport);

        TelegramChannel channel = new TelegramChannel(client, message -> {
            received.add(message);
            latch.countDown();
        });

        channel.start();
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        channel.stop();

        assertEquals(2, received.size());
        assertEquals("Hello", received.get(0).text());
        assertEquals("World", received.get(1).text());
    }

    @Test
    void skips_updates_without_text() throws InterruptedException {
        AtomicInteger callbackCount = new AtomicInteger(0);
        AtomicInteger calls = new AtomicInteger(0);
        CountDownLatch pollLatch = new CountDownLatch(1);

        TelegramApiClient.ApiTransport transport = (url, body) -> {
            if (calls.getAndIncrement() == 0) {
                pollLatch.countDown();
                return """
                    {"ok":true,"result":[
                      {"update_id":1,"message":{"message_id":1,"from":{"id":42,"username":"a","first_name":"A"},"chat":{"id":42,"type":"private"},"text":null,"date":0}}
                    ]}""";
            }
            try { Thread.sleep(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "{\"ok\":true,\"result\":[]}";
        };
        TelegramApiClient client = new TelegramApiClient("tok", transport);
        TelegramChannel channel = new TelegramChannel(client, m -> callbackCount.incrementAndGet());
        channel.start();
        pollLatch.await(3, TimeUnit.SECONDS);
        Thread.sleep(100);
        channel.stop();
        assertEquals(0, callbackCount.get());
    }

    @Test
    void start_isIdempotent() {
        TelegramApiClient.ApiTransport transport = (url, body) -> {
            try { Thread.sleep(10_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "{\"ok\":true,\"result\":[]}";
        };
        TelegramApiClient client = new TelegramApiClient("tok", transport);
        TelegramChannel channel = new TelegramChannel(client, m -> {});
        channel.start();
        channel.start(); // second call should be a no-op
        assertTrue(channel.isRunning());
        channel.stop();
        assertFalse(channel.isRunning());
    }

    @Test
    void retries_after_ioException() throws InterruptedException {
        AtomicInteger callCount = new AtomicInteger(0);
        CountDownLatch secondCall = new CountDownLatch(1);

        TelegramApiClient.ApiTransport transport = (url, body) -> {
            int c = callCount.getAndIncrement();
            if (c == 0) throw new IOException("network error");
            secondCall.countDown();
            try { Thread.sleep(10_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "{\"ok\":true,\"result\":[]}";
        };
        TelegramApiClient client = new TelegramApiClient("tok", transport);
        TelegramChannel channel = new TelegramChannel(client, m -> {});
        channel.start();
        assertTrue(secondCall.await(10, TimeUnit.SECONDS));
        channel.stop();
    }
}
