package io.github.brunorafael7.bugtrail.model;

import java.util.List;

/** Progress and results of a run. {@code example} marks a result written by hand. */
public record RunState(
        RunStatus status,
        boolean example,
        String message,
        long sequences,
        long calls,
        double seconds,
        List<String> recent,
        List<Bug> bugs) {

    public static final RunState IDLE =
            new RunState(RunStatus.IDLE, false, "", 0, 0, 0, List.of(), List.of());

    public RunState {
        message = message == null ? "" : message;
        recent = recent == null ? List.of() : List.copyOf(recent);
        bugs = bugs == null ? List.of() : List.copyOf(bugs);
    }
}
