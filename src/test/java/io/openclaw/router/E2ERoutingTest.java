package io.openclaw.router;

import io.openclaw.agent.AgentContext;
import io.openclaw.agent.AgentRuntime;
import io.openclaw.channel.telegram.DmPolicy;
import io.openclaw.channel.telegram.TelegramApiClient;
import io.openclaw.channel.telegram.model.TelegramChat;
import io.openclaw.channel.telegram.model.TelegramMessage;
import io.openclaw.channel.telegram.model.TelegramUser;
import io.openclaw.llm.mock.MockLlmProvider;
import io.openclaw.session.SessionManager;
import io.openclaw.session.store.SessionStore;
import io.openclaw.agent.ToolExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end routing tests: Telegram message → MessageRouter → AgentRuntime →
 * AgentReplyDispatcher → TelegramApiClient.
 *
 * <p>Uses MockLlmProvider and an in-memory/temp-dir SessionStore; no real HTTP.
 */
class E2ERoutingTest {

    @TempDir
    Path tempDir;

    MockLlmProvider   llm;
    SessionManager    sessionManager;
    SessionStore      sessionStore;
    AgentRuntime      agentRuntime;
    AgentContext      agentContext;

    @BeforeEach
    void setUp() {
        llm            = new MockLlmProvider();
        sessionManager = new SessionManager();
        sessionStore   = new SessionStore(tempDir);
        agentRuntime   = new AgentRuntime(llm, sessionManager, sessionStore, ToolExecutor.noOp());
        agentContext   = AgentContext.builder()
            .agentId("test-agent")
            .agentName("TestBot")
            .basePrompt("You are a test bot.")
            .build();
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static TelegramMessage privateMsg(long userId, String text) {
        TelegramUser user = new TelegramUser(userId, "user" + userId, "User");
        TelegramChat chat = new TelegramChat(userId, "private");
        return new TelegramMessage(1L, user, chat, text, 0L);
    }

    private static TelegramMessage groupMsg(long chatId, long userId, String text) {
        TelegramUser user = new TelegramUser(userId, "user" + userId, "User");
        TelegramChat chat = new TelegramChat(chatId, "group");
        return new TelegramMessage(2L, user, chat, text, 0L);
    }

    // -----------------------------------------------------------------------
    // T15.1 + T15.2: DM message reaches agent → reply sent to Telegram
    // -----------------------------------------------------------------------

    @Test
    void privateDm_happyPath_replySentToTelegram() throws InterruptedException {
        llm.enqueueText("Hello from the bot!");

        List<String> sentBodies = new ArrayList<>();
        CountDownLatch replySent = new CountDownLatch(1);

        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            if (url.contains("sendMessage")) {
                sentBodies.add(body);
                replySent.countDown();
            }
            return "{\"ok\":true,\"result\":{}}";
        });

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.open());

        router.route(privateMsg(42L, "hi bot"));

        assertTrue(replySent.await(5, TimeUnit.SECONDS), "Reply was not sent within timeout");
        assertEquals(1, sentBodies.size());
        assertTrue(sentBodies.get(0).contains("chat_id"));
        // The reply should contain the bot's text (escaped for MarkdownV2)
        assertTrue(sentBodies.get(0).contains("Hello from the bot"));
    }

    // -----------------------------------------------------------------------
    // DmPolicy CLOSED — message must be silently dropped
    // -----------------------------------------------------------------------

    @Test
    void dmPolicy_closed_messageDropped() throws InterruptedException {
        List<String> calls = new ArrayList<>();
        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            calls.add(url);
            return "{\"ok\":true,\"result\":{}}";
        });

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.closed());

        router.route(privateMsg(42L, "should be dropped"));

        // Give virtual thread time to run (it should NOT run)
        Thread.sleep(300);
        assertTrue(calls.isEmpty(), "No API calls should be made for rejected users");
        assertEquals(0, llm.getCapturedRequests().size());
    }

    // -----------------------------------------------------------------------
    // DmPolicy ALLOWLIST — unknown user rejected, known user allowed
    // -----------------------------------------------------------------------

    @Test
    void dmPolicy_allowlist_unknownUserRejected() throws InterruptedException {
        TelegramApiClient apiClient = new TelegramApiClient("tok",
            (url, body) -> "{\"ok\":true,\"result\":{}}");

        DmPolicy policy = DmPolicy.allowlist(100L); // only user 100 allowed
        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, policy);

        router.route(privateMsg(999L, "I am not allowed"));

        Thread.sleep(300);
        assertEquals(0, llm.getCapturedRequests().size());
    }

    @Test
    void dmPolicy_allowlist_knownUserAllowed() throws InterruptedException {
        llm.enqueueText("Welcome!");

        CountDownLatch latch = new CountDownLatch(1);
        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            if (url.contains("sendMessage")) latch.countDown();
            return "{\"ok\":true,\"result\":{}}";
        });

        DmPolicy policy = DmPolicy.allowlist(100L);
        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, policy);

        router.route(privateMsg(100L, "hello"));

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    // -----------------------------------------------------------------------
    // Group message → group session key
    // -----------------------------------------------------------------------

    @Test
    void groupMessage_usesGroupSessionKey() throws InterruptedException {
        llm.enqueueText("Group reply");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> sentBody = new AtomicReference<>();
        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            if (url.contains("sendMessage")) {
                sentBody.set(body);
                latch.countDown();
            }
            return "{\"ok\":true,\"result\":{}}";
        });

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.open());

        long groupChatId = -100123456L;
        router.route(groupMsg(groupChatId, 42L, "hello group"));

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        // Reply chat_id should be the group chat id
        assertTrue(sentBody.get().contains(String.valueOf(groupChatId)));
    }

    // -----------------------------------------------------------------------
    // AgentReplyDispatcher: TurnFailed sends error notice
    // -----------------------------------------------------------------------

    @Test
    void turnFailed_sendsErrorNotice() throws InterruptedException {
        // No reply enqueued → MockLlmProvider will throw → TurnFailed fires
        CountDownLatch latch = new CountDownLatch(1);
        List<String> sentBodies = new ArrayList<>();
        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            if (url.contains("sendMessage")) {
                sentBodies.add(body);
                latch.countDown();
            }
            return "{\"ok\":true,\"result\":{}}";
        });

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.open());

        router.route(privateMsg(42L, "trigger error"));

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertFalse(sentBodies.isEmpty());
        // Error message should contain error code
        assertTrue(sentBodies.get(0).contains("INTERNAL_ERROR")
            || sentBodies.get(0).contains("error")
            || sentBodies.get(0).contains("⚠"));
    }

    // -----------------------------------------------------------------------
    // AgentReplyDispatcher: long reply is chunked
    // -----------------------------------------------------------------------

    @Test
    void longReply_isSentInMultipleChunks() throws InterruptedException {
        // Build a reply that exceeds 4096 chars so it gets split
        String longText = "word ".repeat(1000); // 5000 chars
        llm.enqueueText(longText);

        List<String> sentMessages = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(2); // expect at least 2 chunks
        TelegramApiClient apiClient = new TelegramApiClient("tok", (url, body) -> {
            if (url.contains("sendMessage")) {
                sentMessages.add(body);
                if (latch.getCount() > 0) latch.countDown();
            }
            return "{\"ok\":true,\"result\":{}}";
        });

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.open());

        router.route(privateMsg(42L, "give me a long answer"));

        assertTrue(latch.await(5, TimeUnit.SECONDS), "Expected at least 2 chunks");
        assertTrue(sentMessages.size() >= 2);
    }

    // -----------------------------------------------------------------------
    // Blank/null text messages are silently ignored
    // -----------------------------------------------------------------------

    @Test
    void blankTextMessage_isIgnored() throws InterruptedException {
        TelegramApiClient apiClient = new TelegramApiClient("tok",
            (url, body) -> "{\"ok\":true,\"result\":{}}");

        MessageRouter router = new MessageRouter(
            "test-agent", "tg-test", agentContext, agentRuntime, apiClient, DmPolicy.open());

        TelegramUser user = new TelegramUser(42L, "alice", "Alice");
        TelegramChat chat = new TelegramChat(42L, "private");
        TelegramMessage blankMsg = new TelegramMessage(1L, user, chat, "  ", 0L);

        router.route(blankMsg);

        Thread.sleep(300);
        assertEquals(0, llm.getCapturedRequests().size());
    }
}
