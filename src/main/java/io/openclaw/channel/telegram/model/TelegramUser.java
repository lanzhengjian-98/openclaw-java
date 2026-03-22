package io.openclaw.channel.telegram.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TelegramUser(
    @JsonProperty("id")         long   id,
    @JsonProperty("username")   String username,
    @JsonProperty("first_name") String firstName
) {}
