package io.github.brunorafael7.bugtrail.web;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.brunorafael7.bugtrail.client.ApiAddress;
import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.run.RunState;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import io.github.brunorafael7.bugtrail.postman.PostmanExporter;
import io.github.brunorafael7.bugtrail.project.Examples;
import io.github.brunorafael7.bugtrail.project.ProjectStore;
import io.github.brunorafael7.bugtrail.project.RuleValidator;
import io.github.brunorafael7.bugtrail.run.RunStore;
import io.github.brunorafael7.bugtrail.run.RunSummary;
import io.github.brunorafael7.bugtrail.run.Runner;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The Run and Bugs screens. */
@RestController
@RequestMapping("/api/runs")
public class RunController {

    private static final double MAX_MINUTES = 24 * 60;
    private static final int HISTORY_SIZE = 20;

    public record RunRequest(double minutes) {}

    private final ProjectStore store;
    private final Runner runner;
    private final RunStore runs;
    private final Examples examples;

    public RunController(ProjectStore store, Runner runner, RunStore runs, Examples examples) {
        this.store = store;
        this.runner = runner;
        this.runs = runs;
        this.examples = examples;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RunState start(@RequestBody RunRequest request) {
        if (!(request.minutes() > 0 && request.minutes() <= MAX_MINUTES)) {
            throw badRequest("Choose a time limit from 1 to 1440 minutes.");
        }
        Project project = store.load();
        ApiClient api = new ApiClient(project.settings(), checkedReset(project));
        Duration limit = Duration.ofMillis((long) (request.minutes() * 60_000));
        if (!runner.start(project, api, limit)) {
            throw new RequestException(HttpStatus.CONFLICT, "A test is already running.");
        }
        return runner.snapshot();
    }

    /** The latest runs, newest first. */
    @GetMapping
    public List<RunSummary> history() {
        return runs.list(HISTORY_SIZE);
    }

    @GetMapping("/current")
    public RunState current() {
        return runner.snapshot();
    }

    @PostMapping("/stop")
    public RunState stop() {
        runner.stop();
        return runner.snapshot();
    }

    @GetMapping("/{id}")
    public RunState get(@PathVariable("id") long id) {
        return runs.find(id).orElseThrow(() ->
                new RequestException(HttpStatus.NOT_FOUND, "This test is no longer saved."));
    }

    @GetMapping("/{id}/bugs/{index}/postman")
    public JsonNode exportToPostman(@PathVariable("id") long id, @PathVariable("index") int index) {
        return export(get(id), index, store.load().settings());
    }

    /** A result written by hand, to show the format of the Bugs screen. */
    @GetMapping("/example")
    public RunState example() {
        return examples.result();
    }

    @GetMapping("/example/bugs/{index}/postman")
    public JsonNode exportExampleToPostman(@PathVariable("index") int index) {
        return export(examples.result(), index, examples.project().settings());
    }

    private static JsonNode export(RunState run, int index, ApiSettings settings) {
        if (index < 0 || index >= run.bugs().size()) {
            throw new RequestException(HttpStatus.NOT_FOUND, "This test doesn't have this bug.");
        }
        return PostmanExporter.export(run.bugs().get(index), settings);
    }

    /** Checks that the project can run. Returns its reset operation, or null if it has none. */
    private static Operation checkedReset(Project project) {
        if (project.openapi() == null) {
            throw badRequest("Add an OpenAPI file on the API screen first.");
        }
        Map<String, Operation> operations = OpenApiReader.read(project.openapi()).stream()
                .collect(Collectors.toMap(Operation::id, Function.identity()));
        ApiAddress.problem(project.settings().baseUrl()).ifPresent(problem -> {
            throw badRequest(problem);
        });
        if (project.rules().isEmpty()) {
            throw badRequest("Add at least one rule on the Rules screen first.");
        }
        if (!RuleValidator.check(project.rules(), operations.keySet()).isEmpty()) {
            throw badRequest("Some rules don't match this API file. Fix them on the Rules screen.");
        }
        String reset = project.settings().resetOperation();
        if (!reset.isEmpty() && !operations.containsKey(reset)) {
            throw badRequest("The reset operation isn't in this API file. Choose it again.");
        }
        return operations.get(reset);
    }

    private static RequestException badRequest(String message) {
        return new RequestException(HttpStatus.BAD_REQUEST, message);
    }
}
