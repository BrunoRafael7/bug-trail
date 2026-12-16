"""Write sample_api/openapi.json from the running code. Run from the repo root."""

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

from sample_api.app import create_app  # noqa: E402

target = ROOT / "sample_api" / "openapi.json"
target.write_text(json.dumps(create_app().openapi(), indent=2) + "\n", encoding="utf-8")
print(f"Wrote {target.relative_to(ROOT)}")
