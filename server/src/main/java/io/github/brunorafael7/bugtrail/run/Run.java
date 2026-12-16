package io.github.brunorafael7.bugtrail.run;

import io.github.brunorafael7.bugtrail.client.ApiClient;
import io.github.brunorafael7.bugtrail.engine.RunControl;
import io.github.brunorafael7.bugtrail.model.Bug;
import io.github.brunorafael7.bugtrail.model.RunState;
import io.github.brunorafael7.bugtrail.model.RunStatus;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Progress of one run. The engine writes to it while the screens read it. */
class Run implements RunControl {

    private static final int RECENT_LIMIT = 30;

    private final ApiClient api;
    private final long started = System.nanoTime();
    private final long limit;
    private final Deque<String> recent = new ArrayDeque<>();
    private final List<Bug> bugs = new ArrayList<>();
    private RunStatus status = RunStatus.RUNNING;
    private String message = "";
    private long sequences;
    private double seconds;
    private volatile boolean stopRequested;

    Run(ApiClient api, Duration limit) {
        this.api = api;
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
                status, false, message, sequences, api.calls(), time, List.copyOf(recent), bugs);
    }

    private void end(RunStatus newStatus, String newMessage) {
        seconds = elapsed();
        message = newMessage;
        status = newStatus;
    }

    private boolean timeIsOver() {
        return System.nanoTime() - started >= limit;
    }

    private double elapsed() {
        return Math.round((System.nanoTime() - started) / 1e8) / 10.0;
    }
}
