package io.github.brunorafael7.bugtrail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.engine.ConnectionCheck;
import io.github.brunorafael7.bugtrail.engine.Engine;
import io.github.brunorafael7.bugtrail.engine.RunControl;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.project.Examples;
import io.github.brunorafael7.bugtrail.project.ProjectStore;
import io.github.brunorafael7.bugtrail.run.Runner;
import io.github.brunorafael7.bugtrail.web.ErrorHandler;
import io.github.brunorafael7.bugtrail.web.LocalHostFilter;
import io.github.brunorafael7.bugtrail.web.ProjectController;
import io.github.brunorafael7.bugtrail.web.RunController;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Uses the server the way the screens do. */
class WebTest {

    @TempDir
    Path folder;

    private final ObjectMapper mapper =
            new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private MockMvc web;

    private interface Exploration {
        String explore(Project project, ApiClient api, RunControl run);
    }

    private static Engine engine(Exploration exploration) {
        return new Engine() {
            @Override
            public String name() {
                return "Fake";
            }

            @Override
            public String description() {
                return "For tests";
            }

            @Override
            public String explore(Project project, ApiClient api, RunControl run) {
                return exploration.explore(project, api, run);
            }
        };
    }

    private void start(Engine engine) {
        ProjectStore store = new ProjectStore(mapper, folder.resolve("project.json").toString());
        Runner runner = new Runner(engine);
        Examples examples = new Examples(mapper);
        web = MockMvcBuilders.standaloneSetup(
                        new ProjectController(store, runner, engine, examples),
                        new RunController(store, runner, examples, mapper))
                .setControllerAdvice(new ErrorHandler())
                .addFilters(new LocalHostFilter())
                .build();
    }

    private JsonNode send(int expectedStatus, String method, String path, Object body)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), "/api" + path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body.toString());
        }
        MockHttpServletResponse response = web.perform(builder).andReturn().getResponse();
        assertEquals(expectedStatus, response.getStatus(), response.getContentAsString());
        return mapper.readTree(response.getContentAsString());
    }

    private void loadExample(String address) throws Exception {
        ObjectNode settings = (ObjectNode) send(200, "POST", "/example", null).get("settings");
        send(200, "PUT", "/settings", settings.put("baseUrl", address));
    }

    private JsonNode runToTheEnd() throws Exception {
        send(202, "POST", "/runs", "{\"minutes\":1}");
        return waitForEnd();
    }

    private JsonNode waitForEnd() throws Exception {
        for (int i = 0; i < 500; i++) {
            JsonNode run = send(200, "GET", "/runs/current", null);
            if (!run.path("status").asText().equals("running")) {
                return run;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("The run did not end");
    }

    @Test
    void connectionCheckCallsEachActionOnce() throws Exception {
        start(new ConnectionCheck());
        try (FakeApi api = new FakeApi(request -> request.equals("POST /demo/reset") ? 204 : 200)) {
            loadExample(api.address());
            JsonNode run = runToTheEnd();
            assertEquals("finished", run.path("status").asText(), run.toString());
            assertEquals("Called 6 actions once. None caused a server error.", run.path("message").asText());
            assertEquals(6, run.path("sequences").asInt());
            assertEquals(13, run.path("calls").asInt()); // a reset before each call and one at the end
            assertTrue(api.requests.contains("DELETE /books/1"), api.requests.toString());
            assertTrue(api.requests.contains("POST /loans {\"bookId\":1,\"studentId\":1}"),
                    api.requests.toString());
        }
    }

    @Test
    void aServerErrorBecomesABug() throws Exception {
        start(new ConnectionCheck());
        try (FakeApi api = new FakeApi(request -> request.equals("POST /books") ? 500 : 200)) {
            loadExample(api.address());
            JsonNode run = runToTheEnd();
            assertEquals(1, run.path("bugs").size());
            assertEquals("Add book causes a server error", run.at("/bugs/0/title").asText());
            assertEquals(500, run.at("/bugs/0/path/0/received/status").asInt());
            String collection = send(200, "GET", "/runs/current/bugs/0/postman", null).toString();
            assertTrue(collection.contains("to.be.below(500)"));
        }
    }

    @Test
    void problemsWithTheApiAreExplained() throws Exception {
        start(new ConnectionCheck());
        String address;
        try (FakeApi api = new FakeApi(request -> 401)) {
            address = api.address();
            loadExample(address);
            JsonNode run = runToTheEnd();
            assertEquals("failed", run.path("status").asText());
            assertTrue(run.path("message").asText().contains("answered 401"));
        }
        assertTrue(runToTheEnd().path("message").asText().contains("didn't answer"));
    }

    @Test
    void theProjectSurvivesARestart() throws Exception {
        start(new ConnectionCheck());
        send(200, "POST", "/example", null);
        start(new ConnectionCheck());
        JsonNode state = send(200, "GET", "/state", null);
        assertEquals(10, state.path("rules").size());
        assertEquals(12, state.path("operations").size());
        assertEquals("idle", state.at("/run/status").asText());
    }

    @Test
    void aNewProjectIsEmpty() throws Exception {
        start(new ConnectionCheck());
        JsonNode state = send(200, "GET", "/state", null);
        assertEquals("", state.path("apiTitle").asText());
        assertEquals(0, state.path("operations").size());
    }

    @Test
    void rulesAreCheckedByRow() throws Exception {
        start(new ConnectionCheck());
        JsonNode rules = send(200, "POST", "/example", null).get("rules");
        ((ObjectNode) rules.get(1)).put("action", " ").put("operation", "GET /no").put("errorStatus", 7);
        JsonNode answer = send(400, "PUT", "/rules", rules);
        Set<String> found = new HashSet<>();
        answer.path("problems").forEach(p -> found.add(p.path("row") + p.path("field").asText()));
        assertEquals(Set.of("1action", "1operation", "1errorStatus"), found);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "[]", "nonsense", "{\"openapi\":\"3.1.0\"}", "{\"openapi\":\"3.1.0\",\"paths\":{}}",
        "{\"swagger\":\"2.0\",\"paths\":{}}", "{\"openapi\":\"3.0.0\",\"paths\":{\"/x\":{\"get\":5}}}"
    })
    void wrongApiFilesAreRefused(String document) throws Exception {
        start(new ConnectionCheck());
        assertFalse(send(400, "PUT", "/openapi", document).path("message").asText().isEmpty());
        assertEquals("", send(200, "GET", "/state", null).path("apiTitle").asText());
    }

    @Test
    void settingsAreChecked() throws Exception {
        start(new ConnectionCheck());
        ObjectNode settings = (ObjectNode) send(200, "POST", "/example", null).get("settings");
        send(400, "PUT", "/settings", settings.deepCopy().put("baseUrl", "https://example.com"));
        send(400, "PUT", "/settings", settings.deepCopy().put("resetOperation", "POST /no"));
        send(400, "PUT", "/settings", settings.deepCopy().put("resetOperation", "DELETE /books/{bookId}"));
        JsonNode saved = send(200, "PUT", "/settings", settings.put("baseUrl", " http://localhost:9/ "));
        assertEquals("http://localhost:9", saved.at("/settings/baseUrl").asText());
    }

    @Test
    void aRunNeedsACompleteProject() throws Exception {
        start(new ConnectionCheck());
        String minutes = "{\"minutes\":1}";
        assertTrue(send(400, "POST", "/runs", minutes).path("message").asText().contains("OpenAPI"));
        send(200, "POST", "/example", null);
        send(400, "POST", "/runs", "{\"minutes\":0}");
        send(200, "PUT", "/rules", "[]");
        assertTrue(send(400, "POST", "/runs", minutes).path("message").asText().contains("one rule"));
        send(200, "POST", "/example", null);
        send(200, "PUT", "/openapi", "{\"openapi\":\"3.1.0\",\"paths\":{\"/other\":{\"get\":{}}}}");
        assertTrue(send(400, "POST", "/runs", minutes).path("message").asText().contains("don't match"));
    }

    @Test
    void onlyOneRunIsActiveAndItCanBeStopped() throws Exception {
        start(engine((project, api, run) -> {
            while (!run.shouldStop()) {
                run.sequenceDone("again");
                pause();
            }
            return "";
        }));
        send(200, "POST", "/example", null);
        send(202, "POST", "/runs", "{\"minutes\":1}");
        send(409, "POST", "/runs", "{\"minutes\":1}");
        send(409, "POST", "/runs/example", null);
        Thread.sleep(200);
        send(200, "POST", "/runs/stop", null);
        JsonNode run = waitForEnd();
        assertEquals("You stopped the test.", run.path("message").asText());
        assertTrue(run.path("recent").size() <= 30 && run.path("sequences").asInt() > 30);

        send(202, "POST", "/runs", "{\"minutes\":0.001}");
        assertEquals("The time limit was reached.", waitForEnd().path("message").asText());
    }

    private static void pause() {
        try {
            Thread.sleep(2);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void anEngineCrashIsReported() throws Exception {
        start(engine((project, api, run) -> {
            throw new IllegalStateException("Broken on purpose");
        }));
        send(200, "POST", "/example", null);
        JsonNode run = runToTheEnd();
        assertEquals("failed", run.path("status").asText());
        assertTrue(run.path("message").asText().contains("server log"));
    }

    @Test
    void theExampleResultCanBeExported() throws Exception {
        start(new ConnectionCheck());
        assertTrue(send(200, "POST", "/runs/example", null).path("example").asBoolean());
        JsonNode collection = send(200, "GET", "/runs/current/bugs/0/postman", null);
        assertEquals(11, collection.path("item").size());
        assertEquals("Reset the data", collection.at("/item/0/name").asText());
        assertEquals("Borrow book D", collection.at("/item/10/name").asText());
        assertFalse(collection.toString().contains("demo-librarian-key"));
        send(404, "GET", "/runs/current/bugs/9/postman", null);
    }

    @Test
    void otherHostNamesAreRefused() throws Exception {
        start(new ConnectionCheck());
        int status = web.perform(request(HttpMethod.GET, "/api/state").with(request -> {
            request.setServerName("attacker.example");
            return request;
        })).andReturn().getResponse().getStatus();
        assertEquals(400, status);
    }
}
