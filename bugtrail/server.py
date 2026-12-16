"""HTTP server behind the four screens."""

import json
from pathlib import Path
from typing import Any, Callable

from fastapi import Body, FastAPI, HTTPException
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field
from starlette.middleware.trustedhost import TrustedHostMiddleware

from .client import ApiClient, check_address
from .engine import ENGINE
from .engine.base import Engine
from .models import ApiSettings, Project, Rule, RunState
from .openapi import Operation, read_operations
from .postman import export_bug
from .runner import Runner
from .store import ProjectStore

ROOT = Path(__file__).resolve().parent.parent
EXAMPLES = ROOT / "examples"


class RunRequest(BaseModel):
    minutes: float = Field(default=5, gt=0, le=24 * 60)


def operations_of(project: Project) -> list[Operation]:
    return read_operations(project.openapi) if project.openapi else []


def rule_problems(rules: list[Rule], operations: list[Operation]) -> list[dict]:
    known = {operation.id for operation in operations}
    problems = []

    def add(row: int, field: str, message: str) -> None:
        problems.append({"row": row, "field": field, "message": message})

    for row, rule in enumerate(rules):
        if not rule.action.strip():
            add(row, "action", "Name the action.")
        if rule.operation not in known:
            add(row, "operation", "Choose an operation from the API file.")
        if not rule.allowed_when.strip():
            add(row, "allowed_when", "Say when the action is allowed.")
        for field in ("success_status", "error_status"):
            if not 100 <= getattr(rule, field) <= 599:
                add(row, field, "Use a status from 100 to 599.")
    return problems


def create_app(
    data_file: Path = ROOT / "data" / "project.json",
    engine: Engine = ENGINE,
    make_client: Callable[..., ApiClient] = ApiClient,
) -> FastAPI:
    app = FastAPI(title="BugTrail", docs_url=None, redoc_url=None)
    app.add_middleware(TrustedHostMiddleware, allowed_hosts=["localhost", "127.0.0.1", "testserver"])
    store = ProjectStore(data_file)
    runner = Runner(engine)

    def view() -> dict:
        project = store.load()
        info = (project.openapi or {}).get("info", {})
        return {
            "api_title": str(info.get("title", "Untitled API")) if project.openapi else "",
            "operations": [
                op.model_dump(include={"id", "statuses"}) for op in operations_of(project)
            ],
            "settings": project.settings,
            "rules": project.rules,
            "engine": {"name": engine.name, "description": engine.description},
            "run": runner.snapshot(),
        }

    @app.get("/api/state")
    def get_state():
        return view()

    @app.put("/api/openapi")
    def put_openapi(document: dict[str, Any] = Body()):
        try:
            read_operations(document)
        except (ValueError, AttributeError, TypeError) as error:
            message = str(error) if type(error) is ValueError else "This OpenAPI file is damaged."
            raise HTTPException(400, message) from error
        project = store.load()
        project.openapi = document
        store.save(project)
        return view()

    @app.put("/api/settings")
    def put_settings(settings: ApiSettings):
        settings.base_url = settings.base_url.strip().rstrip("/")
        settings.key_header = settings.key_header.strip()
        problem = check_address(settings.base_url)
        if problem:
            raise HTTPException(400, problem)
        project = store.load()
        if settings.reset_operation:
            if settings.reset_operation not in {op.id for op in operations_of(project)}:
                raise HTTPException(400, "Choose a reset operation from the API file.")
            if "{" in settings.reset_operation:
                raise HTTPException(400, "The reset operation can't have parameters in its path.")
        project.settings = settings
        store.save(project)
        return view()

    @app.put("/api/rules")
    def put_rules(rules: list[Rule]):
        project = store.load()
        problems = rule_problems(rules, operations_of(project))
        if problems:
            raise HTTPException(400, {"message": "Some rules are incomplete.", "problems": problems})
        project.rules = rules
        store.save(project)
        return view()

    @app.post("/api/example")
    def load_example():
        data = json.loads((EXAMPLES / "library-project.json").read_text(encoding="utf-8"))
        data["openapi"] = json.loads((ROOT / "sample_api" / "openapi.json").read_text(encoding="utf-8"))
        store.save(Project.model_validate(data))
        return view()

    @app.post("/api/runs", status_code=202)
    def start_run(request: RunRequest):
        project = store.load()
        operations = {op.id: op for op in operations_of(project)}
        if not operations:
            raise HTTPException(400, "Add an OpenAPI file on the API screen first.")
        problem = check_address(project.settings.base_url)
        if problem:
            raise HTTPException(400, problem)
        if not project.rules:
            raise HTTPException(400, "Add at least one rule on the Rules screen first.")
        if rule_problems(project.rules, list(operations.values())):
            raise HTTPException(400, "Some rules don't match this API file. Fix them on the Rules screen.")
        reset_id = project.settings.reset_operation
        if reset_id and reset_id not in operations:
            raise HTTPException(400, "The reset operation isn't in this API file. Choose it again.")
        client = make_client(project.settings, operations.get(reset_id))
        if not runner.start(project, client, request.minutes * 60):
            client.close()
            raise HTTPException(409, "A test is already running.")
        return runner.snapshot()

    @app.get("/api/runs/current")
    def current_run():
        return runner.snapshot()

    @app.post("/api/runs/stop")
    def stop_run():
        runner.stop()
        return runner.snapshot()

    @app.post("/api/runs/example")
    def example_run():
        text = (EXAMPLES / "library-result.json").read_text(encoding="utf-8")
        if not runner.show_example(RunState.model_validate_json(text)):
            raise HTTPException(409, "Wait for the current test to end, or stop it.")
        return runner.snapshot()

    @app.get("/api/runs/current/bugs/{index}/postman")
    def postman(index: int):
        state = runner.snapshot()
        if not 0 <= index < len(state.bugs):
            raise HTTPException(404, "This bug is no longer in the results.")
        settings = store.load().settings
        if state.example:  # the example always belongs to the sample library API
            example = json.loads((EXAMPLES / "library-project.json").read_text(encoding="utf-8"))
            settings = ApiSettings.model_validate(example["settings"])
        return export_bug(state.bugs[index], settings)

    built = ROOT / "frontend" / "dist"
    if built.is_dir():
        app.mount("/", StaticFiles(directory=built, html=True))
    return app
