package io.github.brunorafael7.bugtrail.run;

import io.github.brunorafael7.bugtrail.model.Bug;
import java.util.List;

/**
 * Progress and results of a run.
 *
 * @param id null when no test was run yet, and in the example
 * @param startedAt an instant such as "2030-01-01T12:00:00Z", or null
 * @param example true for the result written by hand
 * @param recent the latest sequences; only kept while the server runs
 */
public record RunState(
        Long id,
        String startedAt,
        RunStatus status,
        boolean example,
        String message,
        long sequences,
        long calls,
        double seconds,
        List<String> recent,
        List<Bug> bugs) {

    public static final RunState IDLE =
            new RunState(null, null, RunStatus.IDLE, false, "", 0, 0, 0, List.of(), List.of());

    public RunState {
        message = message == null ? "" : message;
        recent = recent == null ? List.of() : List.copyOf(recent);
        bugs = bugs == null ? List.of() : List.copyOf(bugs);
    }
}
