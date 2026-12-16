package io.github.brunorafael7.bugtrail.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Makes one plain value that fits a schema. It doesn't try limits or partitions. */
public final class SampleValues {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final int MAX_DEPTH = 8;

    private SampleValues() {}

    public static JsonNode of(JsonNode document, JsonNode schema) {
        return value(document, schema, 0);
    }

    private static JsonNode value(JsonNode document, JsonNode unresolved, int depth) {
        if (depth > MAX_DEPTH) {
            return JSON.nullNode();
        }
        JsonNode schema = OpenApiReader.resolve(document, unresolved);
        for (String key : new String[] {"default", "example", "const"}) {
            if (schema.has(key)) {
                return schema.get(key);
            }
        }
        if (schema.path("enum").has(0)) {
            return schema.path("enum").get(0);
        }
        for (String key : new String[] {"anyOf", "oneOf", "allOf"}) {
            if (schema.path(key).has(0)) {
                return value(document, schema.path(key).get(0), depth + 1);
            }
        }
        JsonNode type = schema.path("type");
        String kind = type.isArray() ? type.path(0).asText() : type.asText();
        if (kind.equals("object") || schema.has("properties")) {
            ObjectNode object = JSON.objectNode();
            schema.path("properties").fields().forEachRemaining(
                    field -> object.set(field.getKey(), value(document, field.getValue(), depth + 1)));
            return object;
        }
        return switch (kind) {
            case "array" -> JSON.arrayNode().add(value(document, schema.path("items"), depth + 1));
            case "integer", "number" -> schema.has("minimum") ? schema.get("minimum") : JSON.numberNode(1);
            case "boolean" -> JSON.booleanNode(true);
            default -> JSON.textNode(text(schema.path("format").asText()));
        };
    }

    private static String text(String format) {
        return switch (format) {
            case "date" -> "2030-01-01";
            case "date-time" -> "2030-01-01T00:00:00Z";
            default -> "example";
        };
    }
}
