# The engine

The engine decides which calls to make, judges the answers and reports bugs. It
lives in `engine/`, a plain Java library that doesn't know Spring, the database
or the screens. The server gives it the project and shows what it reports, so
those parts don't need to change when the engine does.

## What exists now

`ConnectionCheck` calls each action once and reports only server errors. It
proves the rest of the system works, but it is not the path exploration engine.

## How to add an engine

1. Create a class in `engine/` that implements `Engine`.
2. Return it from the `engine()` method of `BugTrailApplication`.

`explore(project, api, run)` receives:

| Argument | What it offers |
|---|---|
| `project` | The OpenAPI document, the settings and the rules, as the user typed them. |
| `api` | `send` and `sendForJson` to call the API, and `reset` to restore its data. |
| `run` | `shouldStop`, `sequenceDone` and `reportBug`. |

- Call `run.shouldStop()` between calls. The Stop button and the time limit
  depend on it.
- A `Bug` holds setup steps and a path. The last step of the path is the one
  with the wrong answer.
- `api.sendForJson` also returns the JSON answer, which is how an engine learns
  the ids created by earlier steps.

## Not decided yet

- How the text in "Allowed when" and "What changes" is read. Today it is plain
  text that the server stores without interpreting.
- How values, sequences and their order are chosen.
- When two paths count as the same.
- How a long path is reduced without changing which bug it shows.
- How the results are measured.
