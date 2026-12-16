package io.github.brunorafael7.bugtrail.project;

/** What is wrong with one field of the rules table. Rows start at 0. */
public record RuleProblem(int row, String field, String message) {}
