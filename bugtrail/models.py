"""Data shared by the server, the engine and the screens."""

from typing import Any, Literal

from pydantic import BaseModel, Field


class ApiSettings(BaseModel):
    base_url: str = ""
    key_header: str = ""
    key_value: str = ""
    reset_operation: str = ""  # an operation id, such as "POST /demo/reset"


class Rule(BaseModel):
    """One condition of one action, as typed in the rules table."""

    action: str = ""
    operation: str = ""
    allowed_when: str = ""
    changes: str = ""
    success_status: int = 200
    error_status: int = 409
    error_code: str = ""


class Project(BaseModel):
    openapi: dict[str, Any] | None = None
    settings: ApiSettings = Field(default_factory=ApiSettings)
    rules: list[Rule] = Field(default_factory=list)


class Answer(BaseModel):
    """What the API should answer, or did answer. No status means "anything below 500"."""

    status: int | None = None
    code: str | None = None


class Step(BaseModel):
    label: str
    method: str
    path: str
    body: Any = None
    expected: Answer = Field(default_factory=Answer)
    received: Answer = Field(default_factory=Answer)


class Bug(BaseModel):
    """A path whose last step got the wrong answer.

    ``setup`` holds the calls that only create data. Running the reset, then
    ``setup``, then ``path`` must reproduce the bug.
    """

    title: str
    rule: str = ""
    technique: str = ""
    setup: list[Step] = Field(default_factory=list)
    path: list[Step] = Field(min_length=1)
    original_length: int | None = None  # steps in the path before it was reduced


class RunState(BaseModel):
    status: Literal["idle", "running", "finished", "stopped", "failed"] = "idle"
    example: bool = False
    message: str = ""
    sequences: int = 0
    calls: int = 0
    seconds: float = 0
    recent: list[str] = Field(default_factory=list)
    bugs: list[Bug] = Field(default_factory=list)
