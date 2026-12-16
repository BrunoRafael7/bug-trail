package io.github.brunorafael7.bugtrail.model;

import java.util.List;

/**
 * A path whose last step got the wrong answer.
 *
 * <p>Running the reset, then {@code setup}, then {@code path} must reproduce the bug.
 *
 * @param rule the broken rule, or null
 * @param technique the test technique that led to this path, or null
 * @param setup the calls that only create data
 * @param originalLength steps in the path before it was reduced, or null
 */
public record Bug(
        String title,
        String rule,
        String technique,
        List<Step> setup,
        List<Step> path,
        Integer originalLength) {

    public Bug {
        setup = setup == null ? List.of() : List.copyOf(setup);
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("A bug needs at least one step");
        }
        path = List.copyOf(path);
    }
}
