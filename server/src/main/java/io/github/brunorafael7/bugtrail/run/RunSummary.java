package io.github.brunorafael7.bugtrail.run;

/** One line of the list of previous tests. */
public record RunSummary(long id, String startedAt, RunStatus status, long sequences, int bugs) {}
