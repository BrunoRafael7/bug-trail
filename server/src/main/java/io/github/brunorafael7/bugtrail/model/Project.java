package io.github.brunorafael7.bugtrail.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/** Everything the user entered. {@code openapi} is null until a file is added. */
public record Project(JsonNode openapi, ApiSettings settings, List<Rule> rules) {

    public Project {
        openapi = openapi == null || openapi.isNull() ? null : openapi;
        settings = settings == null ? ApiSettings.EMPTY : settings;
        rules = rules == null ? List.of() : List.copyOf(rules);
    }

    public static Project empty() {
        return new Project(null, null, null);
    }

    public Project withOpenapi(JsonNode document) {
        return new Project(document, settings, rules);
    }

    public Project withSettings(ApiSettings newSettings) {
        return new Project(openapi, newSettings, rules);
    }

    public Project withRules(List<Rule> newRules) {
        return new Project(openapi, settings, newRules);
    }
}
