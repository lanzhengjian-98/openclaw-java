package io.openclaw.router;

import io.openclaw.agent.AgentContext;
import io.openclaw.agent.AgentRuntime;
import io.openclaw.channel.telegram.DmPolicy;
import io.openclaw.channel.telegram.TelegramApiClient;
import io.openclaw.channel.telegram.TelegramChannel;
import io.openclaw.channel.telegram.model.TelegramMessage;
import io.openclaw.session.SessionKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Routes inbound Telegram messages to the correct agent session.
 *
 * <p>Responsibilities:
 * <ol>
 *   <li>Apply {@link DmPolicy} — reject users that are not allowed.</li>
 *   <li>Derive a {@link SessionKey} from the message's chat type and IDs.</li>
 *   <li>Create an {@link AgentReplyDispatcher} bound to the reply chat.</li>
 *   <li>Spawn a virtual thread and call {@link AgentRuntime#runTurn}.</li>
 * </ol>
 *
 * <p>Usage — register as a {@link TelegramChannel.MessageCallback}:
 * <pre>
 *   TelegramChannel channel = new TelegramChannel(apiClient, router.asCallback());
 * </pre>
 */
public class MessageRouter {

    private static final Logger log = LoggerFactory.getLogger(MessageRouter.class);

    private final String          agentId;
    private final String          channelName;  // logical name of this Telegram channel
    private final AgentContext    agentContext;
    private final AgentRuntime    agentRuntime;
    private final TelegramApiClient apiClient;
    private final DmPolicy        dmPolicy;

    public MessageRouter(String agentId,
                         String channelName,
                         AgentContext agentContext,
                         AgentRuntime agentRuntime,
                         TelegramApiClient apiClient,
                         DmPolicy dmPolicy) {
        this.agentId      = agentId;
        this.channelName  = channelName;
        this.agentContext = agentContext;
        this.agentRuntime = agentRuntime;
        this.apiClient    = apiClient;
        this.dmPolicy     = dmPolicy;
    }

    // -------------------------------------------------------------------------
    // Callback factory
    // -------------------------------------------------------------------------

    /** Returns {@code this} as a {@link TelegramChannel.MessageCallback}. */
    public TelegramChannel.MessageCallback asCallback() {
        return this::route;
    }

    // -------------------------------------------------------------------------
    // Routing
    // -------------------------------------------------------------------------

    void route(TelegramMessage message) {
        if (message.text() == null || message.text().isBlank()) return;

        String chatType = message.chat() != null ? message.chat().type() : "private";
        long   chatId   = message.chat() != null ? message.chat().id()   : 0L;
        long   userId   = message.from() != null ? message.from().id()   : 0L;

        // DM policy applies only to private chats
        if ("private".equals(chatType) && !dmPolicy.isAllowed(userId)) {
            log.info("DmPolicy rejected userId={} for channel '{}'", userId, channelName);
            return;
        }

        SessionKey key = deriveSessionKey(chatType, chatId, userId);
        AgentReplyDispatcher dispatcher = new AgentReplyDispatcher(apiClient, chatId);

        log.debug("Routing message from user={} chat={} type={} → session={}",
            userId, chatId, chatType, key.toKeyString());

        Thread.ofVirtual()
            .name("agent-turn-" + key.toKeyString())
            .start(() -> agentRuntime.runTurn(key, message.text(), agentContext, dispatcher));
    }

    // -------------------------------------------------------------------------
    // SessionKey derivation
    // -------------------------------------------------------------------------

    private SessionKey deriveSessionKey(String chatType, long chatId, long userId) {
        return switch (chatType) {
            case "private"             -> SessionKey.dm(agentId, channelName, String.valueOf(userId));
            case "group", "supergroup" -> SessionKey.group(agentId, channelName, String.valueOf(chatId));
            case "channel"             -> SessionKey.channel(agentId, channelName, String.valueOf(chatId));
            default                    -> SessionKey.dm(agentId, channelName, String.valueOf(userId));
        };
    }
}
