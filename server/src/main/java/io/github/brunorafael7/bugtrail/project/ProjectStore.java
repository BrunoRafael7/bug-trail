package io.github.brunorafael7.bugtrail.project;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.Rule;
import java.util.List;
import java.util.function.UnaryOperator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/** Keeps the API file, the settings and the rules. There is one project at a time. */
@Repository
public class ProjectStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final ObjectMapper mapper;

    public ProjectStore(JdbcTemplate jdbc, TransactionTemplate transaction, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.mapper = mapper;
    }

    public Project load() {
        return transaction.execute(status -> read());
    }

    /** Changes the saved project and returns the new version. */
    public synchronized Project update(UnaryOperator<Project> change) {
        return transaction.execute(status -> {
            Project project = change.apply(read());
            write(project);
            return project;
        });
    }

    private Project read() {
        List<Rule> rules = jdbc.query(
                "SELECT * FROM rule ORDER BY position",
                (row, number) -> new Rule(
                        row.getString("action"), row.getString("operation"), row.getString("allowed_when"),
                        row.getString("changes"), row.getInt("success_status"), row.getInt("error_status"),
                        row.getString("error_code")));
        return jdbc.queryForObject(
                "SELECT * FROM project",
                (row, number) -> new Project(
                        parse(row.getString("openapi")),
                        new ApiSettings(
                                row.getString("base_url"), row.getString("key_header"),
                                row.getString("key_value"), row.getString("reset_operation")),
                        rules));
    }

    private void write(Project project) {
        ApiSettings settings = project.settings();
        jdbc.update(
                "UPDATE project SET openapi = ?, base_url = ?, key_header = ?, key_value = ?,"
                        + " reset_operation = ?",
                project.openapi() == null ? null : project.openapi().toString(),
                settings.baseUrl(), settings.keyHeader(), settings.keyValue(), settings.resetOperation());
        jdbc.update("DELETE FROM rule");
        for (int i = 0; i < project.rules().size(); i++) {
            Rule rule = project.rules().get(i);
            jdbc.update(
                    "INSERT INTO rule VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    i, rule.action(), rule.operation(), rule.allowedWhen(), rule.changes(),
                    rule.successStatus(), rule.errorStatus(), rule.errorCode());
        }
    }

    private JsonNode parse(String openapi) {
        if (openapi == null) {
            return null;
        }
        try {
            return mapper.readTree(openapi);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The saved OpenAPI file isn't valid JSON", e);
        }
    }
}
