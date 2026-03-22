package io.openclaw.channel.telegram;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChannelRegistryTest {

    private static TelegramChannel noopChannel() {
        TelegramApiClient.ApiTransport t = (url, body) -> {
            try { Thread.sleep(30_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "{\"ok\":true,\"result\":[]}";
        };
        return new TelegramChannel(new TelegramApiClient("tok", t), m -> {});
    }

    @Test
    void register_and_get() {
        ChannelRegistry registry = new ChannelRegistry();
        TelegramChannel ch = noopChannel();
        registry.register("default", ch);
        assertSame(ch, registry.get("default"));
        assertTrue(registry.contains("default"));
        assertEquals(1, registry.size());
    }

    @Test
    void remove_stopsAndRemovesChannel() {
        ChannelRegistry registry = new ChannelRegistry();
        TelegramChannel ch = noopChannel();
        registry.register("default", ch);
        ch.start();
        assertTrue(ch.isRunning());

        boolean removed = registry.remove("default");

        assertTrue(removed);
        assertFalse(ch.isRunning());
        assertFalse(registry.contains("default"));
    }

    @Test
    void remove_nonExistent_returnsFalse() {
        ChannelRegistry registry = new ChannelRegistry();
        assertFalse(registry.remove("nobody"));
    }

    @Test
    void startAll_startsAllChannels() {
        ChannelRegistry registry = new ChannelRegistry();
        TelegramChannel ch1 = noopChannel();
        TelegramChannel ch2 = noopChannel();
        registry.register("a", ch1);
        registry.register("b", ch2);

        registry.startAll();

        assertTrue(ch1.isRunning());
        assertTrue(ch2.isRunning());

        registry.stopAll();
    }

    @Test
    void stopAll_stopsAllChannels() {
        ChannelRegistry registry = new ChannelRegistry();
        TelegramChannel ch1 = noopChannel();
        TelegramChannel ch2 = noopChannel();
        registry.register("a", ch1);
        registry.register("b", ch2);
        ch1.start();
        ch2.start();

        registry.stopAll();

        assertFalse(ch1.isRunning());
        assertFalse(ch2.isRunning());
    }

    @Test
    void names_returnsAllRegisteredNames() {
        ChannelRegistry registry = new ChannelRegistry();
        registry.register("alpha", noopChannel());
        registry.register("beta", noopChannel());
        assertTrue(registry.names().containsAll(java.util.List.of("alpha", "beta")));
    }
}
