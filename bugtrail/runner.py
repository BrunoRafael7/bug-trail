"""Run the engine in the background and keep its progress."""

import logging
import threading
import time

from .client import ApiClient, ApiUnavailable
from .engine.base import Engine
from .models import Bug, Project, RunState

log = logging.getLogger(__name__)
RECENT_LIMIT = 30


class _Run:
    """Progress of one run. It is the RunControl given to the engine."""

    def __init__(self, api: ApiClient, seconds: float):
        self.api = api
        self.state = RunState(status="running")
        self._lock = threading.Lock()
        self._stop = threading.Event()
        self._started = time.monotonic()
        self._deadline = self._started + seconds

    def stop(self) -> None:
        self._stop.set()

    def should_stop(self) -> bool:
        return self._stop.is_set() or time.monotonic() >= self._deadline

    def sequence_done(self, summary: str) -> None:
        with self._lock:
            self.state.sequences += 1
            self.state.recent = [summary, *self.state.recent][:RECENT_LIMIT]

    def report_bug(self, bug: Bug) -> None:
        with self._lock:
            self.state.bugs.append(bug.model_copy(deep=True))

    def finish(self, status: str, message: str) -> None:
        with self._lock:
            self._measure()
            self.state.message = message
            self.state.status = status

    def _measure(self) -> None:
        self.state.calls = self.api.calls
        self.state.seconds = round(time.monotonic() - self._started, 1)

    def snapshot(self) -> RunState:
        with self._lock:
            if self.state.status == "running":
                self._measure()
            return self.state.model_copy(deep=True)

    def ending(self, message: str) -> tuple[str, str]:
        if self._stop.is_set():
            return "stopped", "You stopped the test."
        if time.monotonic() >= self._deadline:
            return "stopped", "The time limit was reached."
        return "finished", message


class Runner:
    """Holds the current run. Only one can be active."""

    def __init__(self, engine: Engine):
        self.engine = engine
        self._lock = threading.Lock()
        self._current: _Run | None = None
        self._example: RunState | None = None

    def snapshot(self) -> RunState:
        with self._lock:
            if self._example:
                return self._example.model_copy(deep=True)
            return self._current.snapshot() if self._current else RunState()

    def start(self, project: Project, api: ApiClient, seconds: float) -> bool:
        """Start a run, or return False when one is already active."""
        with self._lock:
            if self._active():
                return False
            self._example = None
            self._current = run = _Run(api, seconds)
        threading.Thread(target=self._work, args=(project, run), daemon=True).start()
        return True

    def stop(self) -> None:
        with self._lock:
            if self._current:
                self._current.stop()

    def show_example(self, state: RunState) -> bool:
        with self._lock:
            if self._active():
                return False
            self._example = state
            return True

    def _active(self) -> bool:
        return self._current is not None and self._current.snapshot().status == "running"

    def _work(self, project: Project, run: _Run) -> None:
        try:
            run.finish(*run.ending(self.engine.explore(project, run.api, run)))
        except ApiUnavailable as error:
            run.finish("failed", str(error))
        except Exception:
            log.exception("The engine failed")
            run.finish("failed", "The engine stopped with an internal error. See the server log.")
        finally:
            run.api.close()
