package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** A message received from the human / channel. */
public final class UserMessageRecord implements SessionRecord {

    private final String  type;
    private final Instant ts;
    private final String  content;
    private final String  senderId;   // optional channel-specific sender ID

    @JsonCreator
    public UserMessageRecord(
            @JsonProperty("type")     String  type,
            @JsonProperty("ts")       Instant ts,
            @JsonProperty("content")  String  content,
            @JsonProperty("senderId") String  senderId) {
        this.type     = TYPE_USER_MSG;
        this.ts       = ts      != null ? ts : Instant.now();
        this.content  = content;
        this.senderId = senderId;
    }

    public UserMessageRecord(String content, String senderId) {
        this(TYPE_USER_MSG, Instant.now(), content, senderId);
    }

    @Override public String  getType()     { return type;     }
    @Override public Instant getTs()       { return ts;       }
    public    String  getContent()         { return content;  }
    public    String  getSenderId()        { return senderId; }
}
