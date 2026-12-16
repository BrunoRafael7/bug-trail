package io.github.brunorafael7.bugtrail.postman;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import io.github.brunorafael7.bugtrail.model.Answer;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.Step;
import java.util.ArrayList;
import java.util.List;

/** Turns a bug into a Postman collection that reproduces it. */
public final class PostmanExporter {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final String SCHEMA =
            "https://schema.getpostman.com/json/collection/v2.1.0/collection.json";

    private PostmanExporter() {}

    public static ObjectNode export(Bug bug, ApiSettings settings) {
        List<Step> steps = new ArrayList<>();
        if (!settings.resetOperation().isEmpty()) {
            String[] reset = settings.resetOperation().split(" ", 2);
            steps.add(new Step(
                    "Reset the data", reset[0], reset[1], null, Answer.NO_SERVER_ERROR, null));
        }
        steps.addAll(bug.setup());
        steps.addAll(bug.path());

        ObjectNode collection = JSON.objectNode();
        collection.putObject("info")
                .put("name", bug.title())
                .put("description", "Run the whole collection in order. "
                        + "The last request fails while the bug exists. "
                        + "Fill in the apiKey variable if the API needs a key.")
                .put("schema", SCHEMA);
        ArrayNode items = collection.putArray("item");
        steps.forEach(step -> items.add(item(step, settings)));
        ArrayNode variables = collection.putArray("variable");
        variables.addObject().put("key", "baseUrl").put("value", settings.baseUrl());
        variables.addObject().put("key", "apiKey").put("value", "");
        return collection;
    }

    private static ObjectNode item(Step step, ApiSettings settings) {
        ObjectNode item = JSON.objectNode().put("name", step.label());
        ObjectNode request = item.putObject("request").put("method", step.method());
        ArrayNode headers = request.putArray("header");
        if (!settings.keyHeader().isEmpty()) {
            headers.addObject().put("key", settings.keyHeader()).put("value", "{{apiKey}}");
        }
        if (step.body() != null) {
            headers.addObject().put("key", "Content-Type").put("value", "application/json");
            ObjectNode body = request.putObject("body")
                    .put("mode", "raw")
                    .put("raw", step.body().toPrettyString());
            body.putObject("options").putObject("raw").put("language", "json");
        }
        ObjectNode url = request.putObject("url").put("raw", "{{baseUrl}}" + step.path());
        url.putArray("host").add("{{baseUrl}}");
        ArrayNode path = url.putArray("path");
        for (String part : step.path().substring(1).split("/")) {
            path.add(part);
        }
        item.putArray("response");
        ObjectNode event = item.putArray("event").addObject().put("listen", "test");
        ArrayNode lines = event.putObject("script").put("type", "text/javascript").putArray("exec");
        script(step.expected()).forEach(lines::add);
        return item;
    }

    private static List<String> script(Answer expected) {
        if (expected.status() == null) {
            return List.of(
                    "pm.test(\"No server error\", () => {",
                    "    pm.expect(pm.response.code).to.be.below(500);",
                    "});");
        }
        List<String> lines = new ArrayList<>();
        lines.add("pm.test(\"Answers " + expected.status() + "\", () => {");
        lines.add("    pm.response.to.have.status(" + expected.status() + ");");
        if (expected.code() != null) {
            lines.add("    pm.expect(pm.response.json().code).to.eql("
                    + TextNode.valueOf(expected.code()) + ");");
        }
        lines.add("});");
        return lines;
    }
}
