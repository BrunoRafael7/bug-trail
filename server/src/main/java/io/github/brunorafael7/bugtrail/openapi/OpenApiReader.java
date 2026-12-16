package io.github.brunorafael7.bugtrail.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads the operations of an OpenAPI 3 document. */
public final class OpenApiReader {

    private static final List<String> METHODS = List.of("get", "post", "put", "patch", "delete");
    private static final int MAX_REFERENCES = 20;

    private OpenApiReader() {}

    public static List<Operation> read(JsonNode document) {
        if (!document.path("openapi").asText().startsWith("3")) {
            throw new OpenApiException(
                    "This isn't an OpenAPI 3 file. Export the API description as OpenAPI 3 JSON.");
        }
        if (!document.path("paths").isObject()) {
            throw new OpenApiException("This OpenAPI file has no paths.");
        }
        List<Operation> operations = new ArrayList<>();
        document.path("paths").fields().forEachRemaining(entry -> {
            JsonNode item = resolve(document, entry.getValue());
            for (String method : METHODS) {
                if (item.path(method).isObject()) {
                    operations.add(operation(document, entry.getKey(), method, item));
                }
            }
        });
        if (operations.isEmpty()) {
            throw new OpenApiException("This OpenAPI file has no operations.");
        }
        return operations;
    }

    private static Operation operation(JsonNode document, String path, String method, JsonNode item) {
        JsonNode details = item.path(method);
        Map<String, JsonNode> parameters = new LinkedHashMap<>();
        for (JsonNode list : List.of(item.path("parameters"), details.path("parameters"))) {
            for (JsonNode entry : list) {
                JsonNode parameter = resolve(document, entry);
                if (parameter.path("in").asText().equals("path")) {
                    parameters.put(
                            parameter.path("name").asText(), resolve(document, parameter.path("schema")));
                }
            }
        }
        List<String> statuses = new ArrayList<>();
        details.path("responses").fieldNames().forEachRemaining(statuses::add);
        statuses.sort(null);
        JsonNode schema = resolve(document, details.path("requestBody"))
                .path("content").path("application/json").path("schema");
        String verb = method.toUpperCase(Locale.ROOT);
        return new Operation(
                verb + " " + path, verb, path, List.copyOf(statuses), parameters,
                schema.isMissingNode() ? null : resolve(document, schema));
    }

    /** Follows local references, such as "#/components/schemas/Book". Never returns null. */
    public static JsonNode resolve(JsonNode document, JsonNode node) {
        JsonNode current = node;
        for (int i = 0; i < MAX_REFERENCES; i++) {
            String reference = current.path("$ref").asText("");
            if (reference.isEmpty()) {
                return current;
            }
            if (!reference.startsWith("#/")) {
                return MissingNode.getInstance();
            }
            current = document.at(reference.substring(1));
        }
        return MissingNode.getInstance(); // a chain this long is a loop
    }
}
