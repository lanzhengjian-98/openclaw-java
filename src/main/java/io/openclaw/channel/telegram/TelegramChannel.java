package io.openclaw.channel.telegram;

import io.openclaw.channel.telegram.model.TelegramMessage;
import io.openclaw.channel.telegram.model.TelegramUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Long-polling Telegram channel.
 *
 * <p>Runs a blocking poll loop on a virtual thread. Each received message is
 * delivered to the registered {@link MessageCallback}. The loop automatically
 * acknowledges updates by advancing the offset.
 *
 * <p>Lifecycle: {@link #start()} → (running) → {@link #stop()} → (stopped).
 * Calling {@link #start()} more than once is a no-op.
 */
public class TelegramChannel {

    private static final Logger log = LoggerFactory.getLogger(TelegramChannel.class);

    /** Seconds to wait for new updates (Telegram long-poll window). */
    private static final int POLL_TIMEOUT_SECONDS = 30;

    /** Seconds to pause before retrying after a network error. */
    private static final int ERROR_BACKOFF_SECONDS = 5;

    @FunctionalInterface
    public interface MessageCallback {
        void onMessage(TelegramMessage message);
    }

    private final TelegramApiClient apiClient;
    private final MessageCallback   callback;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong    offset  = new AtomicLong(0L);

    private Thread pollThread;

    public TelegramChannel(TelegramApiClient apiClient, MessageCallback callback) {
        this.apiClient = apiClient;
        this.callback  = callback;
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    /**
     * Starts the polling loop on a virtual thread. No-op if already running.
     */
    public synchronized void start() {
        if (running.compareAndSet(false, true)) {
            pollThread = Thread.ofVirtual().name("telegram-poll").start(this::pollLoop);
            log.info("TelegramChannel started");
        }
    }

    /**
     * Signals the polling loop to stop and waits for the thread to finish.
     */
    public synchronized void stop() {
        if (running.compareAndSet(true, false)) {
            if (pollThread != null) {
                pollThread.interrupt();
                try {
                    pollThread.join(10_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                pollThread = null;
            }
            log.info("TelegramChannel stopped");
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    // -------------------------------------------------------------------------
    // Poll loop
    // -------------------------------------------------------------------------

    private void pollLoop() {
        log.debug("Poll loop starting, offset={}", offset.get());
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                List<TelegramUpdate> updates =
                    apiClient.getUpdates(offset.get(), POLL_TIMEOUT_SECONDS);

                for (TelegramUpdate update : updates) {
                    // Advance offset to acknowledge this update
                    offset.accumulateAndGet(update.updateId() + 1, Math::max);

                    if (update.message() != null && update.message().text() != null) {
                        deliverSafely(update.message());
                    }
                }

            } catch (IOException e) {
                if (!running.get()) break;   // expected during shutdown
                log.warn("Telegram poll error (retrying in {}s): {}", ERROR_BACKOFF_SECONDS, e.getMessage());
                sleep(ERROR_BACKOFF_SECONDS * 1_000L);
            }
        }
        log.debug("Poll loop exiting");
    }

    private void deliverSafely(TelegramMessage message) {
        try {
            callback.onMessage(message);
        } catch (Exception e) {
            log.error("MessageCallback threw for message {}: {}", message.messageId(), e.getMessage(), e);
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
