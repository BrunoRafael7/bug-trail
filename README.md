# BugTrail

BugTrail is being built to find API bugs that only appear after several calls in
a certain order, and to show the shortest path that reproduces each one.

For example, a library allows 3 loans per student. Each call works when tested
alone, but this sequence fails because the API still counts the returned book:

```
borrow A, borrow B, borrow C, return B, borrow D
expected 201, received 409 LOAN_LIMIT
```

You give it three things: the API's OpenAPI file, its rules and its address. The
tested API can be written in any language.

**Status: in development.** The screens, the server, the database and the sample
API work. The engine that explores paths is not built yet. The current one,
"Connection check", calls each action once and reports only server errors.

## Parts

| Folder | What it is | Built with |
|---|---|---|
| `engine/` | Decides what to call and reports bugs. A plain library, without AI or ML. | Java 17 |
| `server/` | Runs the engine and saves the rules, the test runs and the bugs. | Spring Boot, SQLite |
| `frontend/` | The four screens: API, Rules, Run and Bugs. | React, Vite |
| `sample-library-api/` | An invented library API to test. Its rules are in [docs/rules.md](docs/rules.md). | Python, FastAPI |

A second sample API, in Spring Boot, is planned. It will show that the engine
isn't tied to one API or language.

## Run it

You need JDK 17 or newer, Maven 3.6.3 or newer, Python 3.10 or newer, and
Node.js 22.12 or newer to build the screens.

Build the screens and the server:

```
cd frontend
npm install
npm run build
cd ..
mvn package
```

Start the sample API in one terminal:

```
cd sample-library-api
python3 -m venv .venv
source .venv/bin/activate        # Windows: .venv\Scripts\activate
pip install -r requirements-dev.txt
python -m uvicorn library_api.app:app --port 8001
```

Start BugTrail in another, from the main folder:

```
java -jar server/target/bugtrail-server-0.1.0.jar
```

Open http://127.0.0.1:8000 and choose "Load the library example".

## The four screens

| Screen | What you do |
|---|---|
| API | Add the OpenAPI file, the address, the test key and the reset operation. |
| Rules | Say when each action is allowed, what it changes and which error to expect. |
| Run | Start or stop a test, follow its progress and open previous tests. |
| Bugs | See each bug with its path, the expected answer and the received one. Export it to Postman. |

On the Bugs screen, "Show an example result" displays a result written by hand,
so you can see the format before the engine exists.

## Limits

- Only APIs running on this computer can be tested, because tests create and
  delete data.
- The API file must be OpenAPI 3, in JSON.
- There is one project at a time. It is saved in `bugtrail.db`, in the folder
  where the server was started. The test key is stored there as plain text, so
  don't use a real one.

## Development

- `mvn test` runs the JUnit tests of the engine and the server.
- `pytest`, inside `sample-library-api/`, tests the sample API.
- `npm run dev`, inside `frontend/`, reloads the screens as you edit, while the
  server is running.
- To build another engine, read [docs/ENGINE.md](docs/ENGINE.md).
- After changing the routes of the sample API, run `python export_openapi.py`
  inside its folder.

The first version of this repository was written with the help of an AI assistant.

## License

MIT
