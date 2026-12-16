"""What every engine receives and must provide. See docs/ENGINE.md."""

from typing import Protocol

from ..client import ApiClient
from ..models import Bug, Project


class RunControl(Protocol):
    def should_stop(self) -> bool:
        """True when the user pressed Stop or the time is over. Check it often."""

    def sequence_done(self, summary: str) -> None:
        """Count one finished sequence and show its summary on the Run screen."""

    def report_bug(self, bug: Bug) -> None:
        """Show a bug on the Bugs screen."""


class Engine(Protocol):
    name: str
    description: str

    def explore(self, project: Project, api: ApiClient, run: RunControl) -> str:
        """Look for bugs until done or told to stop. Return a closing message."""
