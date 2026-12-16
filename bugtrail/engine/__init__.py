"""The engine in use. To change it, import another one here."""

from .connection_check import ConnectionCheck

ENGINE = ConnectionCheck()
