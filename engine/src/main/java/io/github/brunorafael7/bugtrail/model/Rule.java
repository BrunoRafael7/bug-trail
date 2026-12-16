package io.github.brunorafael7.bugtrail.model;

/** One condition of one action, as typed in the rules table. */
public record Rule(
        String action,
        String operation,
        String allowedWhen,
        String changes,
        int successStatus,
        int errorStatus,
        String errorCode) {

    public Rule {
        action = action == null ? "" : action;
        operation = operation == null ? "" : operation;
        allowedWhen = allowedWhen == null ? "" : allowedWhen;
        changes = changes == null ? "" : changes;
        errorCode = errorCode == null ? "" : errorCode;
    }
}
