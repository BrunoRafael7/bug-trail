"""Start BugTrail and the sample library API. Press Ctrl+C to stop both."""

import signal
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent


def main() -> int:
    if not (ROOT / "frontend" / "dist").is_dir():
        print("Build the screens first:\n  cd frontend\n  npm install\n  npm run build")
        return 1
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))  # so that `finally` also runs
    command = [sys.executable, "-m", "uvicorn", "--log-level", "warning"]
    processes = [
        subprocess.Popen([*command, "sample_api.app:app", "--port", "8001"], cwd=ROOT),
        subprocess.Popen([*command, "--factory", "bugtrail.server:create_app", "--port", "8000"], cwd=ROOT),
    ]
    print("BugTrail:    http://127.0.0.1:8000\nSample API:  http://127.0.0.1:8001/docs")
    try:
        processes[1].wait()
    except KeyboardInterrupt:
        pass
    finally:
        for process in processes:
            process.terminate()
        for process in processes:
            process.wait()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
