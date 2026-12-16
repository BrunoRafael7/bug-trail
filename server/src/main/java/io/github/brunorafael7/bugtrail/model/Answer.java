package io.github.brunorafael7.bugtrail.model;

/**
 * What the API should answer, or did answer.
 *
 * @param status the HTTP status; null in an expected answer means "anything below 500"
 * @param code the "code" field of the JSON answer, or null
 */
public record Answer(Integer status, String code) {

    public static final Answer NO_SERVER_ERROR = new Answer(null, null);
}
