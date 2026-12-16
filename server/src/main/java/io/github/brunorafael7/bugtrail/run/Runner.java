package io.github.brunorafael7.bugtrail.run;

import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.client.ApiUnavailableException;
import io.github.brunorafael7.bugtrail.engine.Engine;
import io.github.brunorafael7.bugtrail.model.Project;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Runs the engine in the background. Only one run can be active. */
@Service
public class Runner {

    private static final Logger log = LoggerFactory.getLogger(Runner.class);

    private final Engine engine;
    private final RunStore store;
    private Run current;

    public Runner(Engine engine, RunStore store) {
        this.engine = engine;
        this.store = store;
        store.closeInterrupted();
    }

    /** The active run or, when there is none, the latest one. */
    public synchronized RunState snapshot() {
        return current == null
                ? store.findLatest().orElse(RunState.IDLE)
                : current.snapshot();
    }

    /** Starts a run, or returns false when one is already active. */
    public synchronized boolean start(Project project, ApiClient api, Duration limit) {
        if (isRunning()) {
            return false;
        }
        Run run = new Run(api, store, limit);
        current = run;
        Thread thread = new Thread(() -> work(project, run), "engine");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    public synchronized void stop() {
        if (current != null) {
            current.requestStop();
        }
    }

    private boolean isRunning() {
        return current != null && current.isRunning();
    }

    private void work(Project project, Run run) {
        try {
            run.finish(engine.explore(project, run.api(), run));
        } catch (ApiUnavailableException e) {
            run.fail(e.getMessage());
        } catch (Exception | StackOverflowError | OutOfMemoryError e) {
            log.error("The engine failed", e);
            run.fail("The engine stopped with an internal error. See the server log.");
        }
    }
}
