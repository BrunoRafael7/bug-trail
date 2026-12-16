"""Keep the project in one JSON file."""

import os
from pathlib import Path

from .models import Project


class ProjectStore:
    def __init__(self, path: Path):
        self._path = path

    def load(self) -> Project:
        if not self._path.exists():
            return Project()
        return Project.model_validate_json(self._path.read_text(encoding="utf-8"))

    def save(self, project: Project) -> None:
        self._path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self._path.with_suffix(".tmp")
        temporary.write_text(project.model_dump_json(indent=2), encoding="utf-8")
        os.replace(temporary, self._path)
