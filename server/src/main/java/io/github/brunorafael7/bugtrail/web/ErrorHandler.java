package io.github.brunorafael7.bugtrail.web;

import io.github.brunorafael7.bugtrail.openapi.OpenApiException;
import io.github.brunorafael7.bugtrail.project.RuleProblem;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Answers errors in the format the screens expect. */
@RestControllerAdvice
public class ErrorHandler {

    public record ErrorView(String message, List<RuleProblem> problems) {}

    @ExceptionHandler
    public ResponseEntity<ErrorView> handle(RequestException error) {
        return ResponseEntity.status(error.status())
                .body(new ErrorView(error.getMessage(), error.problems()));
    }

    @ExceptionHandler
    public ResponseEntity<ErrorView> handle(OpenApiException error) {
        return badRequest(error.getMessage());
    }

    @ExceptionHandler
    public ResponseEntity<ErrorView> handle(HttpMessageNotReadableException error) {
        return badRequest("Some values are not valid. Check the fields.");
    }

    private static ResponseEntity<ErrorView> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorView(message, List.of()));
    }
}
