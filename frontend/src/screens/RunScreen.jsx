import { useEffect, useState } from 'react';
import { call } from '../api.js';

const HEADLINE = {
  idle: 'Ready to test',
  running: 'Testing',
  finished: 'Test finished',
  stopped: 'Test stopped',
  failed: "The test couldn't finish",
};

function duration(seconds) {
  if (seconds < 0.1) return 'Under 0.1 s';
  if (seconds < 60) return `${seconds.toFixed(1)} s`;
  return `${Math.floor(seconds / 60)} min ${Math.floor(seconds % 60)} s`;
}

const RESULT = { running: 'Running', finished: 'Finished', stopped: 'Stopped', failed: 'Failed' };

function History({ run, openRun }) {
  const [runs, setRuns] = useState([]);
  const [error, setError] = useState('');

  useEffect(() => {
    if (run.status === 'running') return;
    call('GET', '/runs').then(setRuns, (problem) => setError(problem.message));
  }, [run.id, run.status]);

  async function open(id) {
    setError('');
    try {
      openRun(await call('GET', `/runs/${id}`));
      window.location.hash = 'bugs';
    } catch (problem) {
      setError(problem.message);
    }
  }

  const previous = runs.filter((item) => item.id !== run.id);
  if (!previous.length && !error) return null;
  return (
    <>
      <h2>Previous tests</h2>
      {error && <p className="notice bad" role="alert">{error}</p>}
      <ul className="log history">
        {previous.map((item) => (
          <li key={item.id}>
            <span>{new Date(item.startedAt).toLocaleString('en', { dateStyle: 'medium', timeStyle: 'short' })}</span>
            <span>{RESULT[item.status]}</span>
            <span>{item.sequences.toLocaleString('en')} {item.sequences === 1 ? 'sequence' : 'sequences'}</span>
            <button className="link" onClick={() => open(item.id)}>{item.bugs} {item.bugs === 1 ? 'bug' : 'bugs'}</button>
          </li>
        ))}
      </ul>
    </>
  );
}

export default function RunScreen({ state, setRun, openRun, rulesDirty }) {
  const [minutes, setMinutes] = useState('5');
  const [error, setError] = useState('');
  const { run } = state;
  const running = run.status === 'running';

  async function send(path, body) {
    setError('');
    try {
      setRun(await call('POST', path, body));
      openRun(null);
    } catch (problem) {
      setError(problem.message);
    }
  }

  return (
    <div className="narrow">
      <h1 aria-live="polite">{HEADLINE[run.status]}</h1>
      {run.message && <p className={run.status === 'failed' ? 'notice bad' : 'lead'}>{run.message}</p>}

      {run.status !== 'idle' && (
        <dl className="figures">
          <div><dt>Sequences run</dt><dd>{run.sequences.toLocaleString('en')}</dd></div>
          <div><dt>API calls</dt><dd>{run.calls.toLocaleString('en')}</dd></div>
          <div><dt>Bugs found</dt><dd className={run.bugs.length ? 'found' : ''}>{run.bugs.length}</dd></div>
          <div><dt>Time</dt><dd>{duration(run.seconds)}</dd></div>
        </dl>
      )}

      <form className="row" onSubmit={(event) => { event.preventDefault(); send('/runs', { minutes: Number(minutes) }); }}>
        {running ? (
          <button type="button" className="danger" onClick={() => send('/runs/stop')}>Stop</button>
        ) : (
          <>
            <button className="primary">{run.status === 'idle' ? 'Test' : 'Test again'}</button>
            <label className="inline">Stop after <input type="number" min="1" max="1440" required value={minutes} onChange={(event) => setMinutes(event.target.value)} /> minutes</label>
          </>
        )}
        {run.bugs.length > 0 && <a href="#bugs" onClick={() => openRun(null)}>See the bugs</a>}
      </form>
      {rulesDirty && !running && <p className="notice">You have unsaved rules. The test uses the last saved version. <a href="#rules">Review rules</a></p>}
      {error && <p className="notice bad" role="alert">{error}</p>}

      <p className="engine"><strong>Engine: {state.engine.name}.</strong> {state.engine.description}</p>

      {run.recent.length > 0 && (
        <>
          <h2>Latest sequences</h2>
          <ol className="log">{run.recent.map((line, index) => <li key={run.sequences - index}>{line}</li>)}</ol>
        </>
      )}
      <History run={run} openRun={openRun} />
    </div>
  );
}
