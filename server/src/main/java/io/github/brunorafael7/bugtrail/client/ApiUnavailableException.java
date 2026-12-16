package io.github.brunorafael7.bugtrail.client;

/** The API under test can't be used. The message is shown to the user. */
public class ApiUnavailableException extends RuntimeException {

    public ApiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
