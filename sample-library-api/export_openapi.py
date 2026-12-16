"""Update the OpenAPI file of BugTrail's library example. Run after changing the routes."""

import json
from pathlib import Path

from library_api.app import create_app

EXAMPLES = Path(__file__).resolve().parent.parent / "server/src/main/resources/examples"

if __name__ == "__main__":
    target = EXAMPLES / "library-openapi.json"
    target.write_text(json.dumps(create_app().openapi(), indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {target}")
