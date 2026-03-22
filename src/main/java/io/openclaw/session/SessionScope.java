package io.openclaw.session;

/** Identifies the type / isolation scope of a {@link SessionKey}. */
public enum SessionScope {
    /** Operator's primary session: {@code agent:<agentId>:main} */
    MAIN,
    /** Per-peer direct-message session: {@code agent:<agentId>:<channel>:dm:<peerId>} */
    DM,
    /** Group-chat session: {@code agent:<agentId>:<channel>:group:<groupId>} */
    GROUP,
    /** Channel/thread session: {@code agent:<agentId>:<channel>:channel:<channelId>} */
    CHANNEL,
    /** Scheduled cron-job session: {@code cron:<jobId>} */
    CRON
}
