package io.github.brunorafael7.bugtrail.openapi;

/** The API file can't be used. The message is shown to the user. */
public class OpenApiException extends RuntimeException {

    public OpenApiException(String message) {
        super(message);
    }
}
