package io.github.brunorafael7.bugtrail.engine;

import io.github.brunorafael7.bugtrail.model.Bug;

/** How an engine reports its progress. */
public interface RunControl {

    /** True when the user pressed Stop or the time is over. Check it between calls. */
    boolean shouldStop();

    /** Counts one finished sequence and shows its summary on the Run screen. */
    void sequenceDone(String summary);

    /** Shows a bug on the Bugs screen. */
    void reportBug(Bug bug);
}
