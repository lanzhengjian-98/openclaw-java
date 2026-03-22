package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.Instant;

/**
 * A single persisted record in a session's JSONL log.
 *
 * <p>Each record carries a {@code type} discriminator and an {@code ts} timestamp.
 * The six concrete types cover the full lifecycle of an agent conversation:
 * <ol>
 *   <li>{@link SessionCreatedRecord}  — session initialised</li>
 *   <li>{@link UserMessageRecord}     — message from the human / channel</li>
 *   <li>{@link AssistantMessageRecord}— complete assistant reply</li>
 *   <li>{@link ToolCallRecord}        — tool invocation by the assistant</li>
 *   <li>{@link ToolResultRecord}      — result returned from a tool</li>
 *   <li>{@link CompactionRecord}      — history compacted into a summary</li>
 * </ol>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes({
    @JsonSubTypes.Type(value = SessionCreatedRecord.class,   name = SessionRecord.TYPE_SESSION_CREATED),
    @JsonSubTypes.Type(value = UserMessageRecord.class,      name = SessionRecord.TYPE_USER_MSG),
    @JsonSubTypes.Type(value = AssistantMessageRecord.class, name = SessionRecord.TYPE_ASSISTANT_MSG),
    @JsonSubTypes.Type(value = ToolCallRecord.class,         name = SessionRecord.TYPE_TOOL_CALL),
    @JsonSubTypes.Type(value = ToolResultRecord.class,       name = SessionRecord.TYPE_TOOL_RESULT),
    @JsonSubTypes.Type(value = CompactionRecord.class,       name = SessionRecord.TYPE_COMPACTION),
})
public sealed interface SessionRecord
        permits SessionCreatedRecord, UserMessageRecord, AssistantMessageRecord,
                ToolCallRecord, ToolResultRecord, CompactionRecord {

    String TYPE_SESSION_CREATED = "session.created";
    String TYPE_USER_MSG        = "msg.user";
    String TYPE_ASSISTANT_MSG   = "msg.assistant";
    String TYPE_TOOL_CALL       = "tool.call";
    String TYPE_TOOL_RESULT     = "tool.result";
    String TYPE_COMPACTION      = "compaction";

    String  getType();
    Instant getTs();
}
