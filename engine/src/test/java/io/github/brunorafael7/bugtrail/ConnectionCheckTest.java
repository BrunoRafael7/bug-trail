package io.github.brunorafael7.bugtrail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.client.ApiUnavailableException;
import io.github.brunorafael7.bugtrail.engine.ConnectionCheck;
import io.github.brunorafael7.bugtrail.engine.RunControl;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Rule;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Runs the engine without the server. */
class ConnectionCheckTest {

    private static final String DOCUMENT = """
            {"openapi": "3.1.0", "paths": {
              "/books": {"post": {"requestBody": {"content": {"application/json": {"schema": {
                "type": "object", "properties": {"title": {"type": "string"}}}}}}}},
              "/books/{id}": {"delete": {"parameters": [
                {"name": "id", "in": "path", "schema": {"type": "integer"}}]}},
              "/reset": {"post": {}}}}
            """;

    private final List<String> sequences = new ArrayList<>();
    private final List<Bug> bugs = new ArrayList<>();
    private final RunControl run = new RunControl() {
        @Override
        public boolean shouldStop() {
            return false;
        }

        @Override
        public void sequenceDone(String summary) {
            sequences.add(summary);
        }

        @Override
        public void reportBug(Bug bug) {
            bugs.add(bug);
        }
    };

    private String explore(String address) throws Exception {
        JsonNode document = new ObjectMapper().readTree(DOCUMENT);
        ApiSettings settings = new ApiSettings(address, "X-Key", "abc", "POST /reset");
        Operation reset = OpenApiReader.read(document).stream()
                .filter(operation -> operation.id().equals("POST /reset")).findFirst().orElseThrow();
        Project project = new Project(document, settings, List.of(
                rule("Add book", "POST /books"),
                rule("Add another book", "POST /books"),
                rule("Delete book", "DELETE /books/{id}")));
        return new ConnectionCheck().explore(project, new ApiClient(settings, reset), run);
    }

    private static Rule rule(String action, String operation) {
        return new Rule(action, operation, "always", "", 200, 409, "");
    }

    @Test
    void callsEachOperationOnceFromACleanStart() throws Exception {
        try (FakeApi api = new FakeApi(request -> 200)) {
            assertEquals("Called 2 actions once. None caused a server error.", explore(api.address()));
            assertEquals(
                    List.of("POST /reset", "POST /books {\"title\":\"example\"}",
                            "POST /reset", "DELETE /books/1", "POST /reset"),
                    api.requests);
            assertEquals("Add book: POST /books answered 200", sequences.get(0));
            assertTrue(bugs.isEmpty());
        }
    }

    @Test
    void reportsServerErrors() throws Exception {
        try (FakeApi api = new FakeApi(request -> request.startsWith("DELETE") ? 500 : 200)) {
            explore(api.address());
            assertEquals(1, bugs.size());
            assertEquals("Delete book causes a server error", bugs.get(0).title());
            assertEquals(500, bugs.get(0).path().get(0).received().status());
            assertEquals("FAKE", bugs.get(0).path().get(0).received().code());
        }
    }

    @Test
    void explainsWhenTheApiCannotBeUsed() throws Exception {
        String address;
        try (FakeApi api = new FakeApi(request -> 401)) {
            address = api.address();
            Exception refused = assertThrows(ApiUnavailableException.class, () -> explore(address));
            assertTrue(refused.getMessage().contains("answered 401"));
        }
        Exception closed = assertThrows(ApiUnavailableException.class, () -> explore(address));
        assertTrue(closed.getMessage().contains("didn't answer"));
    }
}
