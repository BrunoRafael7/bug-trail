"""Calls to the API under test."""

import ipaddress
from typing import Any
from urllib.parse import urlsplit

import httpx

from .models import Answer, ApiSettings
from .openapi import Operation


class ApiUnavailable(Exception):
    """The API under test did not answer. The message is shown to the user."""


def check_address(url: str) -> str | None:
    """Return the problem with an address, or None when it can be used.

    Tests create and delete data, so only addresses on this computer are allowed.
    """
    try:
        parts = urlsplit(url)
        host, _ = parts.hostname, parts.port
    except ValueError:
        return "This address isn't valid. Use one like http://127.0.0.1:8001."
    if parts.scheme not in ("http", "https") or not host:
        return "Use a full address, such as http://127.0.0.1:8001."
    if host != "localhost":
        try:
            local = ipaddress.ip_address(host).is_loopback
        except ValueError:
            local = False
        if not local:
            return "Use an API running on this computer. Tests create and delete data."
    return None


class ApiClient:
    def __init__(self, settings: ApiSettings, reset: Operation | None = None,
                 transport: httpx.BaseTransport | None = None):
        headers = {settings.key_header: settings.key_value} if settings.key_header else {}
        self._reset = reset
        self.calls = 0
        self._http = httpx.Client(
            base_url=settings.base_url, headers=headers, timeout=10,
            trust_env=False, transport=transport,
        )

    def send(self, method: str, path: str, body: Any = None) -> Answer:
        """Make one call. ``code`` is the "code" field of a JSON answer, if it has one."""
        return self.send_raw(method, path, body)[0]

    def send_raw(self, method: str, path: str, body: Any = None) -> tuple[Answer, Any]:
        """Like ``send``, and also return the decoded JSON, or None."""
        self.calls += 1
        try:
            response = self._http.request(method, path, json=body)
        except httpx.TimeoutException as error:
            raise ApiUnavailable(f"{method} {path} took more than 10 seconds to answer.") from error
        except httpx.HTTPError as error:
            raise ApiUnavailable(
                f"The API at {self._http.base_url} didn't answer. Check that it's running."
            ) from error
        try:
            data = response.json()
        except ValueError:
            data = None
        code = data.get("code") if isinstance(data, dict) else None
        return Answer(status=response.status_code, code=str(code) if code else None), data

    def reset(self) -> None:
        """Put the API back to its starting data, when a reset operation was chosen."""
        if self._reset is None:
            return
        answer = self.send(self._reset.method, self._reset.path)
        if answer.status is None or answer.status >= 300:
            raise ApiUnavailable(
                f"The reset call {self._reset.id} answered {answer.status}. "
                "Check the key and the reset operation on the API screen."
            )

    def close(self) -> None:
        self._http.close()
