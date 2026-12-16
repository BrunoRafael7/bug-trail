package io.github.brunorafael7.library;

import java.util.Locale;

/** A refused request. {@code code} tells programs why; the message tells people. */
public class LibraryException extends RuntimeException {

    private final int status;
    private final String code;

    private LibraryException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    static LibraryException ruleBroken(String code, String message) {
        return new LibraryException(409, code, message);
    }

    static LibraryException notFound(String what) {
        return new LibraryException(404, what.toUpperCase(Locale.ROOT) + "_NOT_FOUND", what + " not found");
    }

    static LibraryException invalid(String message) {
        return new LibraryException(400, "INVALID_REQUEST", message);
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }
}
