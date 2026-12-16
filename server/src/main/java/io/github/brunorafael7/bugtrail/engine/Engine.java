package io.github.brunorafael7.bugtrail.engine;

import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.model.Project;

/** Decides which calls to make and reports the bugs it finds. See docs/ENGINE.md. */
public interface Engine {

    String name();

    String description();

    /**
     * Looks for bugs until it is done or told to stop.
     *
     * @return a closing message for the Run screen
     */
    String explore(Project project, ApiClient api, RunControl run);
}
