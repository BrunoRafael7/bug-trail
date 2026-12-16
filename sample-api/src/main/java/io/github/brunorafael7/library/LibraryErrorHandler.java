package io.github.brunorafael7.library;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class LibraryErrorHandler {

    public record ErrorView(String code, String message) {}

    @ExceptionHandler
    public ResponseEntity<ErrorView> handle(LibraryException error) {
        return ResponseEntity.status(error.status())
                .body(new ErrorView(error.code(), error.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorView> handleUnreadable() {
        return handle(LibraryException.invalid("The request has missing or invalid values"));
    }
}
