package io.github.brunorafael7.bugtrail.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/** One operation of the API. {@code bodySchema} is null when it takes no JSON body. */
public record Operation(
        String id,
        String method,
        String path,
        List<String> statuses,
        Map<String, JsonNode> pathParameters,
        JsonNode bodySchema) {}
