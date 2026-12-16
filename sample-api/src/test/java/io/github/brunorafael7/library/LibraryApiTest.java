package io.github.brunorafael7.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

class LibraryApiTest {

    private static final Path EXAMPLES = Path.of("..", "server", "src", "main", "resources", "examples");

    private final ObjectMapper mapper = new ObjectMapper();
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new LibraryController(new Library()))
            .setControllerAdvice(new LibraryErrorHandler())
            .addFilters(new KeyFilter())
            .build();

    private MockHttpServletResponse send(String method, String path, String body, String key)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        if (key != null) {
            builder.header("X-Api-Key", key);
        }
        return web.perform(builder).andReturn().getResponse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "POST   | /books    | {\"isbn\":\"1\",\"title\":\"A\",\"copies\":1} | 201 |",
        "POST   | /books    | {\"isbn\":\"1\",\"title\":\"A\",\"copies\":0} | 400 | INVALID_REQUEST",
        "POST   | /books    | {\"isbn\":\"\",\"title\":\"A\",\"copies\":1}  | 400 | INVALID_REQUEST",
        "POST   | /books    | not json                                      | 400 | INVALID_REQUEST",
        "POST   | /loans    | {\"bookId\":1}                                | 400 | INVALID_REQUEST",
        "POST   | /loans    | {\"bookId\":1,\"studentId\":1}                | 404 | BOOK_NOT_FOUND",
        "GET    | /books    |                                               | 200 |",
        "GET    | /books/9  |                                               | 404 | BOOK_NOT_FOUND",
        "GET    | /books/x  |                                               | 400 | INVALID_REQUEST",
        "DELETE | /books/9  |                                               | 404 | BOOK_NOT_FOUND",
        "POST   | /demo/clock | {\"days\":366}                              | 400 | INVALID_REQUEST",
        "POST   | /demo/reset |                                             | 204 |",
    })
    void statusesAndCodes(String method, String path, String body, int status, String code)
            throws Exception {
        MockHttpServletResponse answer = send(method, path, body, KeyFilter.DEMO_KEY);
        assertEquals(status, answer.getStatus());
        if (code != null) {
            assertEquals(code, mapper.readTree(answer.getContentAsString()).path("code").asText());
        }
    }

    @Test
    void changesNeedTheKey() throws Exception {
        assertEquals(401, send("POST", "/demo/reset", null, null).getStatus());
        assertEquals(401, send("POST", "/demo/reset", null, "wrong").getStatus());
        assertEquals(200, send("GET", "/books", null, null).getStatus());
    }

    /** The example bug shows a wrong last answer. This API must give the expected one. */
    @Test
    void theExampleBugDoesNotExistHere() throws Exception {
        JsonNode bug = mapper.readTree(EXAMPLES.resolve("library-result.json").toFile()).at("/bugs/0");
        List<JsonNode> steps = new ArrayList<>();
        bug.path("setup").forEach(steps::add);
        bug.path("path").forEach(steps::add);
        for (JsonNode step : steps) {
            JsonNode body = step.path("body");
            MockHttpServletResponse answer = send(
                    step.path("method").asText(), step.path("path").asText(),
                    body.isObject() ? body.toString() : null, KeyFilter.DEMO_KEY);
            assertEquals(
                    step.at("/expected/status").asInt(), answer.getStatus(), step.path("label").asText());
        }
    }

    @Test
    void theOpenApiFileListsTheSameOperations() throws Exception {
        Set<String> inCode = new TreeSet<>();
        for (Method method : LibraryController.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(GetMapping.class)) {
                inCode.add("get " + method.getAnnotation(GetMapping.class).value()[0]);
            } else if (method.isAnnotationPresent(PostMapping.class)) {
                inCode.add("post " + method.getAnnotation(PostMapping.class).value()[0]);
            } else if (method.isAnnotationPresent(DeleteMapping.class)) {
                inCode.add("delete " + method.getAnnotation(DeleteMapping.class).value()[0]);
            }
        }
        Set<String> inFile = new TreeSet<>();
        mapper.readTree(EXAMPLES.resolve("library-openapi.json").toFile()).path("paths").fields()
                .forEachRemaining(path -> path.getValue().fieldNames()
                        .forEachRemaining(method -> inFile.add(method + " " + path.getKey())));
        assertEquals(inCode, inFile);
    }
}
