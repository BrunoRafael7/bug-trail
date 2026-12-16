import json
import time
from pathlib import Path

import httpx
import pytest
from fastapi.testclient import TestClient

from bugtrail.client import ApiClient, check_address
from bugtrail.models import Answer, Bug, RunState, Step
from bugtrail.openapi import read_operations, simple_value
from bugtrail.server import create_app
from sample_api import app as sample
from sample_api.store import Library

EXAMPLES = Path(__file__).parent.parent / "examples"


class FakeEngine:
    """Runs a function given by the test as the engine."""

    name, description = "Fake", "For tests"

    def __init__(self, explore):
        self._explore = explore

    def explore(self, project, api, run):
        return self._explore(project, api, run)


def sample_client(settings, reset=None, target=None):
    """An ApiClient that talks to the sample API in memory."""
    inner = TestClient(target or sample.create_app(), raise_server_exceptions=False)

    def handle(request):
        answer = inner.request(request.method, request.url.path,
                               content=request.read(), headers=dict(request.headers))
        return httpx.Response(answer.status_code, content=answer.content)

    return ApiClient(settings, reset, transport=httpx.MockTransport(handle))


def make(tmp_path, **options):
    options.setdefault("make_client", sample_client)
    return TestClient(create_app(tmp_path / "project.json", **options))


def wait_for_end(web):
    for _ in range(200):
        state = web.get("/api/runs/current").json()
        if state["status"] != "running":
            return state
        time.sleep(0.02)
    raise AssertionError("the run did not end")


def test_example_project_runs_from_start_to_end(tmp_path):
    web = make(tmp_path)
    state = web.post("/api/example").json()
    assert len(state["operations"]) == 12 and len(state["rules"]) == 10
    assert web.post("/api/runs", json={}).status_code == 202
    run = wait_for_end(web)
    assert (run["status"], run["sequences"], run["bugs"]) == ("finished", 6, [])
    assert run["calls"] == 13  # a reset and a call per action, then a last reset
    assert "None caused a server error" in run["message"]


def test_server_error_becomes_a_bug(tmp_path, monkeypatch):
    def broken(*_):
        raise RuntimeError("broken on purpose")

    monkeypatch.setattr(Library, "add_book", broken)
    web = make(tmp_path)
    web.post("/api/example")
    web.post("/api/runs", json={})
    [bug] = wait_for_end(web)["bugs"]
    assert bug["title"] == "Add book causes a server error"
    assert bug["path"][0]["received"]["status"] == 500


def test_project_survives_a_restart(tmp_path):
    make(tmp_path).post("/api/example")
    assert len(make(tmp_path).get("/api/state").json()["rules"]) == 10


def test_rules_are_checked_by_row(tmp_path):
    web = make(tmp_path)
    rules = web.post("/api/example").json()["rules"]
    rules[1] |= {"action": " ", "operation": "GET /nowhere", "error_status": 7}
    answer = web.put("/api/rules", json=rules)
    assert answer.status_code == 400
    found = {(p["row"], p["field"]) for p in answer.json()["detail"]["problems"]}
    assert found == {(1, "action"), (1, "operation"), (1, "error_status")}


@pytest.mark.parametrize("document", [
    {}, {"openapi": "3.1.0"}, {"openapi": "3.1.0", "paths": {}}, {"swagger": "2.0", "paths": {}},
    {"openapi": "3.0.0", "paths": {"/x": {"get": {"parameters": 5}}}},
])
def test_wrong_api_files_are_refused(tmp_path, document):
    answer = make(tmp_path).put("/api/openapi", json=document)
    assert answer.status_code == 400 and isinstance(answer.json()["detail"], str)


def test_run_needs_a_complete_project(tmp_path):
    web = make(tmp_path)
    assert "OpenAPI" in web.post("/api/runs", json={}).json()["detail"]
    web.post("/api/example")
    web.put("/api/rules", json=[])
    assert "rule" in web.post("/api/runs", json={}).json()["detail"]
    web.post("/api/example")
    web.put("/api/openapi", json={"openapi": "3.1.0", "paths": {"/other": {"get": {}}}})
    assert "don't match" in web.post("/api/runs", json={}).json()["detail"]


@pytest.mark.parametrize("url, usable", [
    ("http://127.0.0.1:8001", True), ("http://localhost:3000", True), ("http://[::1]:80", True),
    ("https://example.com", False), ("http://192.168.0.5", False), ("ftp://localhost", False),
    ("http://localhost.example.com", False), ("127.0.0.1:8001", False), ("http://localhost:abc", False),
    ("http://localhost@example.com", False), ("", False),
])
def test_only_this_computer_can_be_tested(url, usable):
    assert (check_address(url) is None) == usable


def test_stop_and_single_active_run(tmp_path):
    def endless(project, api, run):
        while not run.should_stop():
            run.sequence_done("again")
            time.sleep(0.005)
        return ""

    web = make(tmp_path, engine=FakeEngine(endless))
    web.post("/api/example")
    web.post("/api/runs", json={})
    assert web.post("/api/runs", json={}).status_code == 409
    assert web.post("/api/runs/example").status_code == 409
    web.post("/api/runs/stop")
    run = wait_for_end(web)
    assert (run["status"], run["message"]) == ("stopped", "You stopped the test.")
    assert len(run["recent"]) <= 30
    web.post("/api/runs", json={"minutes": 0.001})
    assert wait_for_end(web)["message"] == "The time limit was reached."


def test_engine_failures_are_reported(tmp_path):
    def crash(*_):
        raise KeyError("oops")

    web = make(tmp_path, engine=FakeEngine(crash))
    web.post("/api/example")
    web.post("/api/runs", json={})
    run = wait_for_end(web)
    assert run["status"] == "failed" and "server log" in run["message"]


def test_wrong_key_explains_the_reset_failure(tmp_path):
    web = make(tmp_path)
    settings = web.post("/api/example").json()["settings"] | {"key_value": "wrong"}
    web.put("/api/settings", json=settings)
    web.post("/api/runs", json={})
    run = wait_for_end(web)
    assert run["status"] == "failed" and "answered 401" in run["message"]


def replay(target):
    """Run the example bug against an API and return the last answer."""
    state = RunState.model_validate_json((EXAMPLES / "library-result.json").read_text())
    settings = json.loads((EXAMPLES / "library-project.json").read_text())["settings"]
    from bugtrail.models import ApiSettings
    api = sample_client(ApiSettings(**settings), target=target)
    [bug] = state.bugs
    steps = [*bug.setup, *bug.path]
    answers = [api.send(s.method, s.path, s.body) for s in steps]
    assert answers[:-1] == [s.received for s in steps[:-1]]
    return bug.path[-1], answers[-1]


def test_example_bug_is_possible(monkeypatch):
    last, answer = replay(sample.create_app())
    assert answer == last.expected  # the sample API itself is correct

    correct = Library.active_loans

    def counts_returned(self, **filters):
        if "student_id" in filters and "book_id" not in filters:
            return [loan for loan in self.loans.values() if loan.student_id == filters["student_id"]]
        return correct(self, **filters)

    monkeypatch.setattr(Library, "active_loans", counts_returned)
    last, answer = replay(sample.create_app())
    assert answer == last.received


def test_postman_export(tmp_path):
    web = make(tmp_path)
    run = web.post("/api/runs/example").json()
    assert run["example"] is True
    answer = web.get("/api/runs/current/bugs/0/postman")
    names = [item["name"] for item in answer.json()["item"]]
    assert names[0] == "Reset the data" and names[-1] == "Borrow book D" and len(names) == 11
    assert "demo-librarian-key" not in answer.text
    assert web.get("/api/runs/current/bugs/9/postman").status_code == 404


def test_bug_needs_a_path():
    with pytest.raises(ValueError):
        Bug(title="Empty", path=[])
    step = Step(label="x", method="GET", path="/", received=Answer(status=500))
    assert Bug(title="One", path=[step]).path[0].expected.status is None


def test_simple_values_follow_references():
    document = {
        "openapi": "3.0.0",
        "paths": {"/a/{id}": {
            "parameters": [{"name": "id", "in": "path", "schema": {"type": "integer"}}],
            "post": {"requestBody": {"content": {"application/json": {
                "schema": {"$ref": "#/components/schemas/Node"}}}}},
        }},
        "components": {"schemas": {"Node": {"type": "object", "properties": {
            "size": {"type": "integer", "minimum": 4},
            "kind": {"enum": ["small", "big"]},
            "child": {"$ref": "#/components/schemas/Node"},
        }}}},
    }
    [operation] = read_operations(document)
    assert operation.id == "POST /a/{id}" and "id" in operation.path_parameters
    value = simple_value(document, operation.body_schema)
    assert (value["size"], value["kind"]) == (4, "small")
