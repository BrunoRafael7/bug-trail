# BugTrail

Some API bugs only appear after several calls in a certain order. BugTrail is
being built to find them and show the shortest path that reproduces each one.

**Status:** the four screens, the server and the sample API work. The engine that
explores paths is not built yet. The current one, "Connection check", calls each
action once and reports only server errors.

## Run it

You need Python 3.10 or newer, and Node.js 22 or newer to build the screens.

```
python3 -m venv .venv
source .venv/bin/activate        # Windows: .venv\Scripts\activate
pip install -r requirements-dev.txt

cd frontend
npm install
npm run build
cd ..

python run.py
```

Open http://127.0.0.1:8000 and choose "Load the library example".

## The four screens

| Screen | What you do |
|---|---|
| API | Add the OpenAPI file, the address, the test key and the reset operation. |
| Rules | Say when each action is allowed, what it changes and which error to expect. |
| Run | Start or stop a test and follow its progress. |
| Bugs | See each bug with its path, the expected answer and the received one. Export it to Postman. |

On the Bugs screen, "Show an example result" displays a result written by hand,
so you can see the format before the engine exists.

## Limits

- Only APIs running on this computer can be tested, because tests create and
  delete data.
- The API file must be OpenAPI 3, in JSON.
- There is one project at a time, saved in `data/project.json`. The test key is
  stored there as plain text, so don't use a real one.
- Results are kept in memory and disappear when the server stops.

## Development

- `bugtrail/`: the server. The engine is isolated in `bugtrail/engine/`; see
  [docs/ENGINE.md](docs/ENGINE.md).
- `frontend/`: the screens, in React. `npm run dev` reloads them as you edit,
  while `python run.py` is running.
- `sample_api/`: an invented library API; see [docs/rules.md](docs/rules.md).
  After changing its routes, run `python scripts/export_openapi.py`.
- `tests/`: run them with `pytest`.

The first version of this repository was written with the help of an AI assistant.

## License

MIT
