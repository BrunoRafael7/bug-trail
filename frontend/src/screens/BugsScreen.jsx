import { useState } from 'react';
import { call } from '../api.js';

const answer = ({ status, code }) => (status === null ? 'No server error' : code ? `${status} ${code}` : String(status));

function Step({ step, failed }) {
  return (
    <li className={failed ? 'failed' : ''}>
      <span className="blaze" aria-hidden="true" />
      <div>
        <strong>{step.label}</strong>
        <code>{step.method} {step.path}{step.body != null && ` ${JSON.stringify(step.body)}`}</code>
        {failed ? (
          <dl className="verdict">
            <div><dt>Expected</dt><dd>{answer(step.expected)}</dd></div>
            <div className="wrong"><dt>Received</dt><dd>{answer(step.received)}</dd></div>
          </dl>
        ) : (
          <span className="status">Answered {answer(step.received)}</span>
        )}
      </div>
    </li>
  );
}

function Bug({ bug, index, runId }) {
  const [error, setError] = useState('');

  async function exportPostman() {
    setError('');
    try {
      const collection = await call('GET', `/runs/${runId}/bugs/${index}/postman`);
      const url = URL.createObjectURL(new Blob([JSON.stringify(collection, null, 2)], { type: 'application/json' }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `bug-${index + 1}.postman_collection.json`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (problem) {
      setError(problem.message);
    }
  }

  const length = `${bug.path.length} ${bug.path.length === 1 ? 'step' : 'steps'}`;
  return (
    <article>
      <h2>{bug.title}</h2>
      <dl className="facts">
        {bug.rule && <div><dt>Rule</dt><dd>{bug.rule}</dd></div>}
        {bug.technique && <div><dt>Technique</dt><dd>{bug.technique}</dd></div>}
        <div><dt>Path</dt><dd>{bug.originalLength > bug.path.length ? `${length}, reduced from ${bug.originalLength}` : length}</dd></div>
      </dl>
      {bug.setup.length > 0 && (
        <details>
          <summary>Setup: {bug.setup.length} {bug.setup.length === 1 ? 'call' : 'calls'} that create the data</summary>
          <ol className="path">{bug.setup.map((step, at) => <Step key={at} step={step} />)}</ol>
        </details>
      )}
      <ol className="path">
        {bug.path.map((step, at) => <Step key={at} step={step} failed={at === bug.path.length - 1} />)}
      </ol>
      <button onClick={exportPostman}>Export to Postman</button>
      {error && <p className="notice bad" role="alert">{error}</p>}
    </article>
  );
}

export default function BugsScreen({ run, opened, openRun }) {
  const [error, setError] = useState('');

  async function showExample() {
    setError('');
    try {
      openRun(await call('GET', '/runs/example'));
    } catch (problem) {
      setError(problem.message);
    }
  }

  const tested = run.status !== 'idle';
  return (
    <div className="narrow">
      <h1>{run.bugs.length ? 'Shortest path to each bug' : tested ? 'No bugs found' : 'No results yet'}</h1>
      {opened && (
        <p className="notice">
          {run.example
            ? <><strong>Example.</strong> {run.message}</>
            : <>Test from {new Date(run.startedAt).toLocaleString('en', { dateStyle: 'medium', timeStyle: 'short' })}.</>}
          {' '}<button className="link" onClick={() => openRun(null)}>Show the latest test</button>
        </p>
      )}
      {!run.bugs.length && (
        <>
          <p className="lead">{tested ? 'That covers only the sequences that were run. It doesn’t prove the API has no bugs.' : 'Run a test and each bug appears here, with the steps that reproduce it.'}</p>
          <div className="row">
            <a className="button primary" href="#run">Go to run</a>
            {run.status !== 'running' && <button onClick={showExample}>Show an example result</button>}
          </div>
        </>
      )}
      {error && <p className="notice bad" role="alert">{error}</p>}
      {run.bugs.map((bug, index) => <Bug key={`${run.id}-${index}`} bug={bug} index={index} runId={run.example ? 'example' : run.id} />)}
    </div>
  );
}
