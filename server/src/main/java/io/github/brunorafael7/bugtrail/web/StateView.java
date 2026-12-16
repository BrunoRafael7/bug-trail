package io.github.brunorafael7.bugtrail.web;

import io.github.brunorafael7.bugtrail.engine.Engine;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Rule;
import io.github.brunorafael7.bugtrail.model.RunState;
import io.github.brunorafael7.bugtrail.openapi.OpenApiReader;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import java.util.List;

/** Everything the screens need to draw themselves. */
public record StateView(
        String apiTitle,
        List<String> operations,
        ApiSettings settings,
        List<Rule> rules,
        EngineView engine,
        RunState run) {

    public record EngineView(String name, String description) {}

    static StateView of(Project project, Engine engine, RunState run) {
        boolean hasApi = project.openapi() != null;
        return new StateView(
                hasApi ? project.openapi().path("info").path("title").asText("Untitled API") : "",
                hasApi
                        ? OpenApiReader.read(project.openapi()).stream().map(Operation::id).toList()
                        : List.of(),
                project.settings(),
                project.rules(),
                new EngineView(engine.name(), engine.description()),
                run);
    }
}
