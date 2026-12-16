-- Runs at every start, so each statement must be safe to repeat.

-- A single row holds the project.
CREATE TABLE IF NOT EXISTS project (
    id              INTEGER PRIMARY KEY CHECK (id = 1),
    openapi         TEXT,
    base_url        TEXT NOT NULL DEFAULT '',
    key_header      TEXT NOT NULL DEFAULT '',
    key_value       TEXT NOT NULL DEFAULT '',
    reset_operation TEXT NOT NULL DEFAULT ''
);

INSERT OR IGNORE INTO project (id) VALUES (1);

CREATE TABLE IF NOT EXISTS rule (
    position       INTEGER PRIMARY KEY,
    action         TEXT    NOT NULL,
    operation      TEXT    NOT NULL,
    allowed_when   TEXT    NOT NULL,
    changes        TEXT    NOT NULL,
    success_status INTEGER NOT NULL,
    error_status   INTEGER NOT NULL,
    error_code     TEXT    NOT NULL
);

CREATE TABLE IF NOT EXISTS test_run (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    started_at TEXT    NOT NULL,
    status     TEXT    NOT NULL,
    message    TEXT    NOT NULL DEFAULT '',
    sequences  INTEGER NOT NULL DEFAULT 0,
    calls      INTEGER NOT NULL DEFAULT 0,
    seconds    REAL    NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS bug (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    run_id          INTEGER NOT NULL REFERENCES test_run (id),
    title           TEXT    NOT NULL,
    rule            TEXT,
    technique       TEXT,
    original_length INTEGER
);

CREATE INDEX IF NOT EXISTS bug_by_run ON bug (run_id);

-- The calls of a bug: first the setup, then the path.
CREATE TABLE IF NOT EXISTS bug_step (
    bug_id          INTEGER NOT NULL REFERENCES bug (id),
    position        INTEGER NOT NULL,
    setup           INTEGER NOT NULL,
    label           TEXT    NOT NULL,
    method          TEXT    NOT NULL,
    path            TEXT    NOT NULL,
    body            TEXT,
    expected_status INTEGER,
    expected_code   TEXT,
    received_status INTEGER,
    received_code   TEXT,
    PRIMARY KEY (bug_id, position)
);
