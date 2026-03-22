package io.openclaw.llm;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Declares a tool that the LLM may invoke.
 *
 * @param name        unique tool identifier (snake_case)
 * @param description human-readable description shown to the model
 * @param inputSchema JSON Schema object describing the tool's input parameters
 */
public record ToolDefinition(String name, String description, JsonNode inputSchema) {}
