package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** Marks the moment a session was first created. */
public final class SessionCreatedRecord implements SessionRecord {

    private final String  type;
    private final Instant ts;
    private final String  key;

    @JsonCreator
    public SessionCreatedRecord(
            @JsonProperty("type") String  type,
            @JsonProperty("ts")   Instant ts,
            @JsonProperty("key")  String  key) {
        this.type = TYPE_SESSION_CREATED;
        this.ts   = ts   != null ? ts : Instant.now();
        this.key  = key;
    }

    public SessionCreatedRecord(String key) {
        this(TYPE_SESSION_CREATED, Instant.now(), key);
    }

    @Override public String  getType() { return type; }
    @Override public Instant getTs()   { return ts;   }
    public    String  getKey()         { return key;  }
}
