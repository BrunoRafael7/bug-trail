package io.github.brunorafael7.bugtrail.model;

import com.fasterxml.jackson.databind.JsonNode;

/** One API call. {@code body} is null when the call sends none. */
public record Step(
        String label, String method, String path, JsonNode body, Answer expected, Answer received) {

    public Step {
        body = body == null || body.isNull() ? null : body;
    }
}
