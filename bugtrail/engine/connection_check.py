"""A minimal engine that proves the API can be called.

It makes one call per action, so it can't find bugs that need several steps.
The path exploration engine will replace it.
"""

from ..client import ApiClient
from ..models import Answer, Bug, Project, Step
from ..openapi import read_operations, simple_value
from .base import RunControl


class ConnectionCheck:
    name = "Connection check"
    description = (
        "Calls each action once and reports server errors only. "
        "It doesn't compare answers with your rules or try longer paths."
    )

    def explore(self, project: Project, api: ApiClient, run: RunControl) -> str:
        operations = {op.id: op for op in read_operations(project.openapi)}
        actions = {rule.operation: rule.action for rule in reversed(project.rules)}
        errors = 0
        for operation_id, action in reversed(actions.items()):
            if run.should_stop():
                return ""
            operation = operations[operation_id]
            path = operation.path
            for name, schema in operation.path_parameters.items():
                value = simple_value(project.openapi, schema)
                path = path.replace("{" + name + "}", str(value))
            body = None
            if operation.body_schema is not None:
                body = simple_value(project.openapi, operation.body_schema)
            api.reset()
            answer = api.send(operation.method, path, body)
            run.sequence_done(f"{action}: {operation.method} {path} answered {answer.status}")
            if answer.status >= 500:
                errors += 1
                run.report_bug(Bug(
                    title=f"{action} causes a server error",
                    path=[Step(label=action, method=operation.method, path=path, body=body,
                               expected=Answer(), received=answer)],
                ))
        api.reset()
        called = f"Called {len(actions)} {'action' if len(actions) == 1 else 'actions'} once."
        return f"{called} {errors or 'None'} caused a server error."
