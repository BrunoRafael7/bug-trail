"""Turn a bug into a Postman collection that reproduces it."""

import json

from .models import ApiSettings, Bug, Step

SCHEMA = "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"


def _request(step: Step, settings: ApiSettings) -> dict:
    headers = [{"key": settings.key_header, "value": "{{apiKey}}"}] if settings.key_header else []
    request = {
        "method": step.method,
        "header": headers,
        "url": {
            "raw": "{{baseUrl}}" + step.path,
            "host": ["{{baseUrl}}"],
            "path": step.path.strip("/").split("/"),
        },
    }
    if step.body is not None:
        headers.append({"key": "Content-Type", "value": "application/json"})
        request["body"] = {
            "mode": "raw",
            "raw": json.dumps(step.body, indent=2, ensure_ascii=False),
            "options": {"raw": {"language": "json"}},
        }
    if step.expected.status is None:
        name, checks = "No server error", ["pm.expect(pm.response.code).to.be.below(500);"]
    else:
        name = f"Answers {step.expected.status}"
        checks = [f"pm.response.to.have.status({step.expected.status});"]
        if step.expected.code:
            checks.append(
                f"pm.expect(pm.response.json().code).to.eql({json.dumps(step.expected.code)});")
    script = [f'pm.test("{name}", () => {{', *(f"    {check}" for check in checks), "});"]
    return {
        "name": step.label,
        "request": request,
        "response": [],
        "event": [{"listen": "test", "script": {"type": "text/javascript", "exec": script}}],
    }


def export_bug(bug: Bug, settings: ApiSettings) -> dict:
    steps = [*bug.setup, *bug.path]
    if settings.reset_operation:
        method, path = settings.reset_operation.split(" ", 1)
        steps.insert(0, Step(label="Reset the data", method=method, path=path))
    return {
        "info": {
            "name": bug.title,
            "description": "Run the whole collection in order. "
                           "The last request fails while the bug exists. "
                           "Fill in the apiKey variable if the API needs a key.",
            "schema": SCHEMA,
        },
        "item": [_request(step, settings) for step in steps],
        "variable": [
            {"key": "baseUrl", "value": settings.base_url},
            {"key": "apiKey", "value": ""},
        ],
    }
