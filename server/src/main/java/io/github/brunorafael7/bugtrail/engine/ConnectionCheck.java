package io.github.brunorafael7.bugtrail.engine;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.model.Answer;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Rule;
import io.github.brunorafael7.bugtrail.model.Step;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import io.github.brunorafael7.bugtrail.openapi.SampleValues;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * A minimal engine that proves the API can be called.
 *
 * <p>It makes one call per action, so it can't find bugs that need several steps. The path
 * exploration engine will replace it.
 */
@Component
public class ConnectionCheck implements Engine {

    @Override
    public String name() {
        return "Connection check";
    }

    @Override
    public String description() {
        return "Calls each action once and reports server errors only. "
                + "It doesn't compare answers with your rules or try longer paths.";
    }

    @Override
    public String explore(Project project, ApiClient api, RunControl run) {
        Map<String, Operation> operations = OpenApiReader.read(project.openapi()).stream()
                .collect(Collectors.toMap(Operation::id, Function.identity()));
        Map<String, String> actions = new LinkedHashMap<>();
        for (Rule rule : project.rules()) {
            actions.putIfAbsent(rule.operation(), rule.action());
        }
        int errors = 0;
        for (Map.Entry<String, String> entry : actions.entrySet()) {
            if (run.shouldStop()) {
                return "";
            }
            String action = entry.getValue();
            Operation operation = operations.get(entry.getKey());
            String path = path(project.openapi(), operation);
            JsonNode body = operation.bodySchema() == null
                    ? null
                    : SampleValues.of(project.openapi(), operation.bodySchema());
            api.reset();
            Answer answer = api.send(operation.method(), path, body);
            run.sequenceDone(
                    action + ": " + operation.method() + " " + path + " answered " + answer.status());
            if (answer.status() >= 500) {
                errors++;
                Step step = new Step(
                        action, operation.method(), path, body, Answer.NO_SERVER_ERROR, answer);
                run.reportBug(new Bug(
                        action + " causes a server error", null, null, List.of(), List.of(step), null));
            }
        }
        api.reset();
        return "Called " + actions.size() + (actions.size() == 1 ? " action" : " actions") + " once. "
                + (errors == 0 ? "None" : errors) + " caused a server error.";
    }

    private static String path(JsonNode document, Operation operation) {
        String path = operation.path();
        for (Map.Entry<String, JsonNode> parameter : operation.pathParameters().entrySet()) {
            String value = SampleValues.of(document, parameter.getValue()).asText();
            path = path.replace(
                    "{" + parameter.getKey() + "}", URLEncoder.encode(value, StandardCharsets.UTF_8));
        }
        return path;
    }
}
