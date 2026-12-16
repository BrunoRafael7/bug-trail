package io.github.brunorafael7.bugtrail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import io.github.brunorafael7.bugtrail.openapi.SampleValues;
import org.junit.jupiter.api.Test;

class OpenApiTest {

    @Test
    void readsReferencesAndMakesValues() throws Exception {
        JsonNode document = new ObjectMapper().readTree("""
                {"openapi": "3.0.0",
                 "paths": {"/a/{id}": {
                   "parameters": [{"name": "id", "in": "path", "schema": {"type": "integer"}}],
                   "post": {"responses": {"404": {}, "200": {}},
                     "requestBody": {"content": {"application/json": {
                       "schema": {"$ref": "#/components/schemas/Node"}}}}}}},
                 "components": {"schemas": {
                   "Loop": {"$ref": "#/components/schemas/Loop"},
                   "Node": {"type": "object", "properties": {
                     "size": {"type": "integer", "minimum": 4},
                     "kind": {"enum": ["small", "big"]},
                     "day": {"type": ["string", "null"], "format": "date"},
                     "loop": {"$ref": "#/components/schemas/Loop"},
                     "child": {"$ref": "#/components/schemas/Node"}}}}}}
                """);
        Operation operation = OpenApiReader.read(document).get(0);
        assertEquals("POST /a/{id}", operation.id());
        assertEquals("[200, 404]", operation.statuses().toString());
        assertTrue(operation.pathParameters().containsKey("id"));

        JsonNode value = SampleValues.of(document, operation.bodySchema());
        assertEquals(4, value.path("size").asInt());
        assertEquals("small", value.path("kind").asText());
        assertEquals("2030-01-01", value.path("day").asText());
        assertTrue(value.path("child").isObject());
    }
}
