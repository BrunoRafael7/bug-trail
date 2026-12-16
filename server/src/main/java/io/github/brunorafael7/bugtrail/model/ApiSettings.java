package io.github.brunorafael7.bugtrail.model;

/** Where the API under test is. The reset operation is an id such as "POST /demo/reset". */
public record ApiSettings(String baseUrl, String keyHeader, String keyValue, String resetOperation) {

    public static final ApiSettings EMPTY = new ApiSettings("", "", "", "");

    public ApiSettings {
        baseUrl = baseUrl == null ? "" : baseUrl.strip().replaceAll("/+$", "");
        keyHeader = keyHeader == null ? "" : keyHeader.strip();
        keyValue = keyValue == null ? "" : keyValue;
        resetOperation = resetOperation == null ? "" : resetOperation;
    }
}
