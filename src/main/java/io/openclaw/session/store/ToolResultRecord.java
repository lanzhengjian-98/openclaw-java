package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/** Records the result returned by a tool execution. */
public final class ToolResultRecord implements SessionRecord {

    private final String   type;
    private final Instant  ts;
    private final String   callId;    // matches ToolCallRecord.callId
    private final boolean  isError;
    private final JsonNode output;    // raw JSON output / error detail

    @JsonCreator
    public ToolResultRecord(
            @JsonProperty("type")    String   type,
            @JsonProperty("ts")      Instant  ts,
            @JsonProperty("callId")  String   callId,
            @JsonProperty("isError") boolean  isError,
            @JsonProperty("output")  JsonNode output) {
        this.type    = TYPE_TOOL_RESULT;
        this.ts      = ts != null ? ts : Instant.now();
        this.callId  = callId;
        this.isError = isError;
        this.output  = output;
    }

    public ToolResultRecord(String callId, boolean isError, JsonNode output) {
        this(TYPE_TOOL_RESULT, Instant.now(), callId, isError, output);
    }

    @Override public String   getType()    { return type;    }
    @Override public Instant  getTs()      { return ts;      }
    public    String   getCallId()                  { return callId;  }
    @com.fasterxml.jackson.annotation.JsonProperty("isError")
    public    boolean  isError()                   { return isError; }
    public    JsonNode getOutput()                 { return output;  }
}
