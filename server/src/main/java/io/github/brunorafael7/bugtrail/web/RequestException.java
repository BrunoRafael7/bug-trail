package io.github.brunorafael7.bugtrail.web;

import io.github.brunorafael7.bugtrail.project.RuleProblem;
import java.util.List;
import org.springframework.http.HttpStatus;

/** A request that can't be done. The message is shown to the user. */
class RequestException extends RuntimeException {

    private final HttpStatus status;
    private final List<RuleProblem> problems;

    RequestException(HttpStatus status, String message) {
        this(status, message, List.of());
    }

    RequestException(HttpStatus status, String message, List<RuleProblem> problems) {
        super(message);
        this.status = status;
        this.problems = problems;
    }

    HttpStatus status() {
        return status;
    }

    List<RuleProblem> problems() {
        return problems;
    }
}
