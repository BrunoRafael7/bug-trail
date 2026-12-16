# BugTrail

Some API bugs only appear after several calls in a certain order. BugTrail is
being built to find them and show the shortest path that reproduces each one.

**Status:** the four screens, the server and the sample API work. The engine that
explores paths is not built yet. The current one, "Connection check", calls each
action once and reports only server errors.

## Run it

You need JDK 17 or newer, Maven 3.6.3 or newer, and Node.js 22.12 or newer to
build the screens.

```
cd frontend
npm install
npm run build
cd ..

mvn package
```

Start the sample API in one terminal and BugTrail in another:

```
java -jar sample-api/target/bugtrail-sample-api-0.1.0.jar
java -jar server/target/bugtrail-server-0.1.0.jar
```

In an IDE, run `LibraryApplication` and `BugTrailApplication` instead.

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
- There is one project at a time, saved in `data/project.json`, inside
  the folder where the server was started. The test key is
  stored there as plain text, so don't use a real one.
- Results are kept in memory and disappear when the server stops.

## Development

- `server/`: the Spring Boot server. The engine is isolated in the `engine`
  package; see [docs/ENGINE.md](docs/ENGINE.md).
- `sample-api/`: an invented library API, also in Spring Boot; see
  [docs/rules.md](docs/rules.md). When its routes change, update
  `server/src/main/resources/examples/library-openapi.json`. A test compares them.
- `frontend/`: the screens, in React. `npm run dev` reloads them as you edit,
  while the server is running.
- `mvn test` runs the tests of both modules.

The first version of this repository was written with the help of an AI assistant.

## License

MIT
