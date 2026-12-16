package io.github.brunorafael7.bugtrail.web;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.brunorafael7.bugtrail.client.ApiAddress;
import io.github.brunorafael7.bugtrail.engine.Engine;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Rule;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import io.github.brunorafael7.bugtrail.project.Examples;
import io.github.brunorafael7.bugtrail.project.ProjectStore;
import io.github.brunorafael7.bugtrail.project.RuleProblem;
import io.github.brunorafael7.bugtrail.project.RuleValidator;
import io.github.brunorafael7.bugtrail.run.Runner;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The API and Rules screens. */
@RestController
@RequestMapping("/api")
public class ProjectController {

    private final ProjectStore store;
    private final Runner runner;
    private final Engine engine;
    private final Examples examples;

    public ProjectController(ProjectStore store, Runner runner, Engine engine, Examples examples) {
        this.store = store;
        this.runner = runner;
        this.engine = engine;
        this.examples = examples;
    }

    @GetMapping("/state")
    public StateView state() {
        return view(store.load());
    }

    @PutMapping("/openapi")
    public StateView putOpenapi(@RequestBody JsonNode document) {
        OpenApiReader.read(document); // refuses files that can't be used
        return view(store.update(project -> project.withOpenapi(document)));
    }

    @PutMapping("/settings")
    public StateView putSettings(@RequestBody ApiSettings settings) {
        ApiAddress.problem(settings.baseUrl()).ifPresent(problem -> {
            throw badRequest(problem);
        });
        return view(store.update(project -> {
            String reset = settings.resetOperation();
            if (!reset.isEmpty() && !operationIds(project).contains(reset)) {
                throw badRequest("Choose a reset operation from the API file.");
            }
            if (reset.contains("{")) {
                throw badRequest("The reset operation can't have parameters in its path.");
            }
            return project.withSettings(settings);
        }));
    }

    @PutMapping("/rules")
    public StateView putRules(@RequestBody List<Rule> rules) {
        return view(store.update(project -> {
            List<RuleProblem> problems = RuleValidator.check(rules, operationIds(project));
            if (!problems.isEmpty()) {
                throw new RequestException(
                        HttpStatus.BAD_REQUEST, "Some rules are incomplete.", problems);
            }
            return project.withRules(rules);
        }));
    }

    @PostMapping("/example")
    public StateView loadExample() {
        return view(store.update(project -> examples.project()));
    }

    private StateView view(Project project) {
        return StateView.of(project, engine, runner.snapshot());
    }

    private static Set<String> operationIds(Project project) {
        return project.openapi() == null
                ? Set.of()
                : OpenApiReader.read(project.openapi()).stream()
                        .map(Operation::id).collect(Collectors.toSet());
    }

    private static RequestException badRequest(String message) {
        return new RequestException(HttpStatus.BAD_REQUEST, message);
    }
}
