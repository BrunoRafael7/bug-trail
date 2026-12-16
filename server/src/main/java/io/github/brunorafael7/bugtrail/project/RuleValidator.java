package io.github.brunorafael7.bugtrail.project;

import io.github.brunorafael7.bugtrail.model.Rule;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Checks that the rules table is complete. It doesn't interpret the conditions. */
public final class RuleValidator {

    private RuleValidator() {}

    public static List<RuleProblem> check(List<Rule> rules, Set<String> operationIds) {
        List<RuleProblem> problems = new ArrayList<>();
        for (int row = 0; row < rules.size(); row++) {
            Rule rule = rules.get(row);
            if (rule.action().isBlank()) {
                problems.add(new RuleProblem(row, "action", "Name the action."));
            }
            if (!operationIds.contains(rule.operation())) {
                problems.add(new RuleProblem(
                        row, "operation", "Choose an operation from the API file."));
            }
            if (rule.allowedWhen().isBlank()) {
                problems.add(new RuleProblem(row, "allowedWhen", "Say when the action is allowed."));
            }
            checkStatus(problems, row, "successStatus", rule.successStatus());
            checkStatus(problems, row, "errorStatus", rule.errorStatus());
        }
        return problems;
    }

    private static void checkStatus(List<RuleProblem> problems, int row, String field, int status) {
        if (status < 100 || status > 599) {
            problems.add(new RuleProblem(row, field, "Use a status from 100 to 599."));
        }
    }
}
