package io.github.brunorafael7.bugtrail.run;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.model.Answer;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.Step;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/** Keeps the test runs and the bugs they found. */
@Repository
public class RunStore {

    private record StepRow(boolean setup, Step step) {}

    private record BugRow(long id, String title, String rule, String technique, Integer originalLength) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final ObjectMapper mapper;

    public RunStore(JdbcTemplate jdbc, TransactionTemplate transaction, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.mapper = mapper;
    }

    /** Saves a run that is starting and returns its id. */
    public long start(String startedAt) {
        return insert("INSERT INTO test_run (started_at, status) VALUES (?, ?)",
                startedAt, RunStatus.RUNNING.name());
    }

    /** Saves how a run ended. Its bugs were already saved. */
    public void finish(RunState run) {
        jdbc.update(
                "UPDATE test_run SET status = ?, message = ?, sequences = ?, calls = ?, seconds = ?"
                        + " WHERE id = ?",
                run.status().name(), run.message(), run.sequences(), run.calls(), run.seconds(), run.id());
    }

    /** Marks the runs that were active when the server closed. */
    public void closeInterrupted() {
        jdbc.update("UPDATE test_run SET status = ?, message = ? WHERE status = ?",
                RunStatus.STOPPED.name(), "The server closed during this test.", RunStatus.RUNNING.name());
    }

    public void addBug(long runId, Bug bug) {
        transaction.execute(status -> {
            long bugId = insert(
                    "INSERT INTO bug (run_id, title, rule, technique, original_length)"
                            + " VALUES (?, ?, ?, ?, ?)",
                    runId, bug.title(), bug.rule(), bug.technique(), bug.originalLength());
            List<Object[]> rows = new ArrayList<>();
            bug.setup().forEach(step -> rows.add(row(bugId, rows.size(), true, step)));
            bug.path().forEach(step -> rows.add(row(bugId, rows.size(), false, step)));
            jdbc.batchUpdate("INSERT INTO bug_step VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", rows);
            return null;
        });
    }

    /** The latest runs, newest first. */
    public List<RunSummary> list(int limit) {
        return jdbc.query(
                "SELECT r.*, (SELECT COUNT(*) FROM bug b WHERE b.run_id = r.id) AS bugs"
                        + " FROM test_run r ORDER BY r.id DESC LIMIT ?",
                (row, number) -> new RunSummary(
                        row.getLong("id"), row.getString("started_at"),
                        RunStatus.valueOf(row.getString("status")),
                        row.getLong("sequences"), row.getInt("bugs")),
                limit);
    }

    public Optional<RunState> findLatest() {
        return list(1).stream().findFirst().flatMap(run -> find(run.id()));
    }

    public Optional<RunState> find(long id) {
        List<Bug> bugs = bugs(id);
        List<RunState> found = jdbc.query(
                "SELECT * FROM test_run WHERE id = ?",
                (row, number) -> new RunState(
                        id, row.getString("started_at"), RunStatus.valueOf(row.getString("status")),
                        false, row.getString("message"), row.getLong("sequences"), row.getLong("calls"),
                        row.getDouble("seconds"), List.of(), bugs),
                id);
        return Optional.ofNullable(DataAccessUtils.singleResult(found));
    }

    private List<Bug> bugs(long runId) {
        List<BugRow> rows = jdbc.query(
                "SELECT * FROM bug WHERE run_id = ? ORDER BY id",
                (row, number) -> new BugRow(
                        row.getLong("id"), row.getString("title"), row.getString("rule"),
                        row.getString("technique"), integer(row, "original_length")),
                runId);
        List<Bug> bugs = new ArrayList<>();
        for (BugRow bug : rows) {
            List<StepRow> steps = jdbc.query(
                    "SELECT * FROM bug_step WHERE bug_id = ? ORDER BY position",
                    (row, number) -> step(row), bug.id());
            bugs.add(new Bug(
                    bug.title(), bug.rule(), bug.technique(),
                    steps.stream().filter(StepRow::setup).map(StepRow::step).toList(),
                    steps.stream().filter(step -> !step.setup()).map(StepRow::step).toList(),
                    bug.originalLength()));
        }
        return bugs;
    }

    private static Object[] row(long bugId, int position, boolean setup, Step step) {
        return new Object[] {
            bugId, position, setup ? 1 : 0, step.label(), step.method(), step.path(),
            step.body() == null ? null : step.body().toString(),
            step.expected().status(), step.expected().code(),
            step.received().status(), step.received().code()
        };
    }

    private StepRow step(ResultSet row) throws SQLException {
        String body = row.getString("body");
        return new StepRow(row.getInt("setup") == 1, new Step(
                row.getString("label"), row.getString("method"), row.getString("path"),
                body == null ? null : parse(body),
                new Answer(integer(row, "expected_status"), row.getString("expected_code")),
                new Answer(integer(row, "received_status"), row.getString("received_code"))));
    }

    private JsonNode parse(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The saved body isn't valid JSON", e);
        }
    }

    private static Integer integer(ResultSet row, String column) throws SQLException {
        int value = row.getInt(column);
        return row.wasNull() ? null : value;
    }

    /** Inserts a row and returns its id. Both statements must use the same connection. */
    private long insert(String sql, Object... values) {
        return transaction.execute(status -> {
            jdbc.update(sql, values);
            return jdbc.queryForObject("SELECT last_insert_rowid()", Long.class);
        });
    }
}
