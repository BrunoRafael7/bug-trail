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
import io.github.brunorafael7.bugtrail.client.ApiUnavailableException;
import io.github.brunorafael7.bugtrail.engine.ConnectionCheck;
import io.github.brunorafael7.bugtrail.engine.Engine;
import io.github.brunorafael7.bugtrail.engine.RunControl;
import io.github.brunorafael7.bugtrail.model.Answer;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Step;
import io.github.brunorafael7.bugtrail.project.Examples;
import io.github.brunorafael7.bugtrail.project.ProjectStore;
import io.github.brunorafael7.bugtrail.run.RunStore;
import io.github.brunorafael7.bugtrail.run.Runner;
import io.github.brunorafael7.bugtrail.web.ErrorHandler;
import io.github.brunorafael7.bugtrail.web.LocalHostFilter;
import io.github.brunorafael7.bugtrail.web.ProjectController;
import io.github.brunorafael7.bugtrail.web.RunController;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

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

    /** Starts a server that keeps its data in the test's folder. */
    private void start(Engine engine) {
        DataSource database = new DriverManagerDataSource(
                "jdbc:sqlite:" + folder.resolve("test.db") + "?foreign_keys=on");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(database);
        JdbcTemplate jdbc = new JdbcTemplate(database);
        TransactionTemplate transaction =
                new TransactionTemplate(new DataSourceTransactionManager(database));
        ProjectStore store = new ProjectStore(jdbc, transaction, mapper);
        RunStore runs = new RunStore(jdbc, transaction, mapper);
        Runner runner = new Runner(engine, runs);
        Examples examples = new Examples(mapper);
        web = MockMvcBuilders.standaloneSetup(
                        new ProjectController(store, runner, engine, examples),
                        new RunController(store, runner, runs, examples))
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
        send(400, "PUT", "/settings", settings.deepCopy().put("resetOperation", "DELETE /books/{book_id}"));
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
    void anUnavailableApiIsExplained() throws Exception {
        start(engine((project, api, run) -> {
            throw new ApiUnavailableException("The API is closed.", null);
        }));
        send(200, "POST", "/example", null);
        assertEquals("The API is closed.", runToTheEnd().path("message").asText());
    }

    @Test
    void runsAndBugsAreSaved() throws Exception {
        JsonNode body = mapper.readTree("{\"bookId\":1}");
        Step first = new Step("Lend", "POST", "/loans", body, new Answer(201, null), new Answer(201, null));
        Step last = new Step(
                "Return", "POST", "/loans/1/return", null, Answer.NO_SERVER_ERROR, new Answer(500, "X"));
        Bug full = new Bug("Full", "a rule", "Boundary value", List.of(first), List.of(first, last), 9);
        Bug small = new Bug("Small", null, null, null, List.of(last), null);
        start(engine((project, api, run) -> {
            run.reportBug(full);
            run.reportBug(small);
            run.sequenceDone("one");
            return "Done.";
        }));
        send(200, "POST", "/example", null);
        JsonNode finished = runToTheEnd();
        assertEquals(mapper.valueToTree(List.of(full, small)).toString(), finished.path("bugs").toString());

        start(new ConnectionCheck()); // another server, with the same database
        JsonNode loaded = send(200, "GET", "/runs/current", null);
        assertEquals("[]", loaded.path("recent").toString());
        ((ObjectNode) loaded).set("recent", finished.path("recent"));
        assertEquals(finished.toString(), loaded.toString());

        String id = loaded.path("id").asText();
        assertEquals(loaded.path("bugs"), send(200, "GET", "/runs/" + id, null).path("bugs"));
        JsonNode history = send(200, "GET", "/runs", null);
        assertEquals(1, history.size());
        assertEquals(2, history.at("/0/bugs").asInt());
        assertEquals("finished", history.at("/0/status").asText());

        JsonNode collection = send(200, "GET", "/runs/" + id + "/bugs/0/postman", null);
        assertEquals(4, collection.path("item").size()); // reset, setup and two steps
        assertTrue(collection.toString().contains("to.be.below(500)"));
        send(404, "GET", "/runs/" + id + "/bugs/2/postman", null);
        send(404, "GET", "/runs/999", null);
    }

    @Test
    void aRunInterruptedByTheServerClosingIsMarked() throws Exception {
        start(engine((project, api, run) -> {
            while (!run.shouldStop()) {
                pause();
            }
            return "";
        }));
        send(200, "POST", "/example", null);
        send(202, "POST", "/runs", "{\"minutes\":0.05}");
        start(new ConnectionCheck());
        JsonNode run = send(200, "GET", "/runs/current", null);
        assertEquals("stopped", run.path("status").asText());
        assertEquals("The server closed during this test.", run.path("message").asText());
    }

    @Test
    void theExampleResultCanBeExported() throws Exception {
        start(new ConnectionCheck());
        assertTrue(send(200, "GET", "/runs/example", null).path("example").asBoolean());
        JsonNode collection = send(200, "GET", "/runs/example/bugs/0/postman", null);
        assertEquals(11, collection.path("item").size());
        assertEquals("Reset the data", collection.at("/item/0/name").asText());
        assertEquals("Borrow book D", collection.at("/item/10/name").asText());
        assertFalse(collection.toString().contains("demo-librarian-key"));
        assertEquals(0, send(200, "GET", "/runs", null).size()); // examples are not saved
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
