package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/**
 * Records that the conversation history up to {@code upToTs} has been
 * summarised and replaced by {@code summary}.
 */
public final class CompactionRecord implements SessionRecord {

    private final String  type;
    private final Instant ts;
    private final Instant upToTs;    // all records before this timestamp are superseded
    private final String  summary;   // LLM-generated summary of the compacted history
    private final int     turnCount; // number of turns that were compacted

    @JsonCreator
    public CompactionRecord(
            @JsonProperty("type")       String  type,
            @JsonProperty("ts")         Instant ts,
            @JsonProperty("upToTs")     Instant upToTs,
            @JsonProperty("summary")    String  summary,
            @JsonProperty("turnCount")  int     turnCount) {
        this.type      = TYPE_COMPACTION;
        this.ts        = ts != null ? ts : Instant.now();
        this.upToTs    = upToTs;
        this.summary   = summary;
        this.turnCount = turnCount;
    }

    public CompactionRecord(Instant upToTs, String summary, int turnCount) {
        this(TYPE_COMPACTION, Instant.now(), upToTs, summary, turnCount);
    }

    @Override public String  getType()      { return type;      }
    @Override public Instant getTs()        { return ts;        }
    public    Instant getUpToTs()           { return upToTs;    }
    public    String  getSummary()          { return summary;   }
    public    int     getTurnCount()        { return turnCount; }
}
