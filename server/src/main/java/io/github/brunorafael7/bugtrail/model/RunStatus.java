package io.github.brunorafael7.bugtrail.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum RunStatus {
    @JsonProperty("idle") IDLE,
    @JsonProperty("running") RUNNING,
    @JsonProperty("finished") FINISHED,
    @JsonProperty("stopped") STOPPED,
    @JsonProperty("failed") FAILED
}
