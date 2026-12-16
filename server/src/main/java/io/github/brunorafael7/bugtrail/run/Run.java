package io.github.brunorafael7.bugtrail.run;

import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.engine.RunControl;
import io.github.brunorafael7.bugtrail.model.Bug;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;

/** One run. The engine writes to it while the screens read it. Bugs and the ending are saved. */
class Run implements RunControl {

    private static final Logger log = LoggerFactory.getLogger(Run.class);
    private static final int RECENT_LIMIT = 30;

    private final ApiClient api;
    private final RunStore store;
    private final String startedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    private final long id;
    private final long started = System.nanoTime();
    private final long limit;
    private final Deque<String> recent = new ArrayDeque<>();
    private final List<Bug> bugs = new ArrayList<>();
    private RunStatus status = RunStatus.RUNNING;
    private String message = "";
    private long sequences;
    private double seconds;
    private volatile boolean stopRequested;

    Run(ApiClient api, RunStore store, Duration limit) {
        this.api = api;
        this.store = store;
        this.id = store.start(startedAt);
        this.limit = limit.toNanos();
    }

    ApiClient api() {
        return api;
    }

    void requestStop() {
        stopRequested = true;
    }

    @Override
    public boolean shouldStop() {
        return stopRequested || timeIsOver();
    }

    @Override
    public synchronized void sequenceDone(String summary) {
        sequences++;
        recent.addFirst(summary);
        if (recent.size() > RECENT_LIMIT) {
            recent.removeLast();
        }
    }

    @Override
    public synchronized void reportBug(Bug bug) {
        store.addBug(id, bug);
        bugs.add(bug);
    }

    synchronized void finish(String closingMessage) {
        if (stopRequested) {
            end(RunStatus.STOPPED, "You stopped the test.");
        } else if (timeIsOver()) {
            end(RunStatus.STOPPED, "The time limit was reached.");
        } else {
            end(RunStatus.FINISHED, closingMessage);
        }
    }

    synchronized void fail(String reason) {
        end(RunStatus.FAILED, reason);
    }

    synchronized boolean isRunning() {
        return status == RunStatus.RUNNING;
    }

    synchronized RunState snapshot() {
        double time = isRunning() ? elapsed() : seconds;
        return new RunState(
                id, startedAt, status, false, message, sequences, api.calls(), time,
                List.copyOf(recent), bugs);
    }

    private void end(RunStatus newStatus, String newMessage) {
        seconds = elapsed();
        message = newMessage;
        status = newStatus;
        try {
            store.finish(snapshot());
        } catch (DataAccessException e) {
            log.error("Can't save the end of run {}", id, e);
        }
    }

    private boolean timeIsOver() {
        return System.nanoTime() - started >= limit;
    }

    private double elapsed() {
        return Math.round((System.nanoTime() - started) / 1e8) / 10.0;
    }
}
