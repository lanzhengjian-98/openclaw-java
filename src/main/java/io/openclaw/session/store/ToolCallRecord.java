package io.openclaw.session.store;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/** Records a tool invocation requested by the assistant. */
public final class ToolCallRecord implements SessionRecord {

    private final String   type;
    private final Instant  ts;
    private final String   callId;    // unique ID to correlate with ToolResultRecord
    private final String   toolName;
    private final JsonNode input;     // raw JSON input passed to the tool

    @JsonCreator
    public ToolCallRecord(
            @JsonProperty("type")     String   type,
            @JsonProperty("ts")       Instant  ts,
            @JsonProperty("callId")   String   callId,
            @JsonProperty("toolName") String   toolName,
            @JsonProperty("input")    JsonNode input) {
        this.type     = TYPE_TOOL_CALL;
        this.ts       = ts != null ? ts : Instant.now();
        this.callId   = callId;
        this.toolName = toolName;
        this.input    = input;
    }

    public ToolCallRecord(String callId, String toolName, JsonNode input) {
        this(TYPE_TOOL_CALL, Instant.now(), callId, toolName, input);
    }

    @Override public String   getType()     { return type;     }
    @Override public Instant  getTs()       { return ts;       }
    public    String   getCallId()          { return callId;   }
    public    String   getToolName()        { return toolName; }
    public    JsonNode getInput()           { return input;    }
}
