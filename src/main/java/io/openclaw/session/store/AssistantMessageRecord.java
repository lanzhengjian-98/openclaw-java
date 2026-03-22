package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** A complete assistant reply (after streaming has finished). */
public final class AssistantMessageRecord implements SessionRecord {

    private final String  type;
    private final Instant ts;
    private final String  content;
    private final int     inputTokens;
    private final int     outputTokens;

    @JsonCreator
    public AssistantMessageRecord(
            @JsonProperty("type")         String  type,
            @JsonProperty("ts")           Instant ts,
            @JsonProperty("content")      String  content,
            @JsonProperty("inputTokens")  int     inputTokens,
            @JsonProperty("outputTokens") int     outputTokens) {
        this.type         = TYPE_ASSISTANT_MSG;
        this.ts           = ts      != null ? ts : Instant.now();
        this.content      = content;
        this.inputTokens  = inputTokens;
        this.outputTokens = outputTokens;
    }

    public AssistantMessageRecord(String content, int inputTokens, int outputTokens) {
        this(TYPE_ASSISTANT_MSG, Instant.now(), content, inputTokens, outputTokens);
    }

    @Override public String  getType()         { return type;         }
    @Override public Instant getTs()           { return ts;           }
    public    String  getContent()             { return content;      }
    public    int     getInputTokens()         { return inputTokens;  }
    public    int     getOutputTokens()        { return outputTokens; }
}
