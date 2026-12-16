import { useCallback, useEffect, useState } from 'react';
import { call } from './api.js';
import ApiScreen from './screens/ApiScreen.jsx';
import BugsScreen from './screens/BugsScreen.jsx';
import RulesScreen from './screens/RulesScreen.jsx';
import RunScreen from './screens/RunScreen.jsx';

const count = (number, word) => `${number} ${word}${number === 1 ? '' : 's'}`;
const currentScreen = () => window.location.hash.slice(1);

function stopsOf(state) {
  const { run } = state;
  const ran = run.status !== 'idle' && !run.example;
  return [
    { id: 'api', name: 'API', note: state.api_title || 'No file yet', done: Boolean(state.api_title && state.settings.base_url) },
    { id: 'rules', name: 'Rules', note: count(state.rules.length, 'rule'), done: state.rules.length > 0 },
    { id: 'run', name: 'Run', note: run.status === 'running' ? 'Running' : ran ? count(run.sequences, 'sequence') : 'Not run yet', done: ran && run.status !== 'running' },
    { id: 'bugs', name: 'Bugs', note: run.example ? 'Example result' : ran ? count(run.bugs.length, 'bug') : 'Nothing yet', done: run.bugs.length > 0 },
  ];
}

export default function App() {
  const [state, setState] = useState(null);
  const [error, setError] = useState('');
  const [screen, setScreen] = useState(currentScreen);
  const [rulesDirty, setRulesDirty] = useState(false);

  const setRun = useCallback((run) => setState((old) => ({ ...old, run })), []);
  const load = useCallback(() => {
    setError('');
    call('GET', '/state').then(setState, (problem) => setError(problem.message));
  }, []);

  useEffect(load, [load]);
  useEffect(() => {
    const follow = () => {
      setScreen(currentScreen());
      window.scrollTo(0, 0);
    };
    window.addEventListener('hashchange', follow);
    return () => window.removeEventListener('hashchange', follow);
  }, []);

  const running = state?.run.status === 'running';
  useEffect(() => {
    if (!running) return undefined;
    let active = true;
    let timer;
    const poll = async () => {
      try {
        const run = await call('GET', '/runs/current');
        if (!active) return;
        setError('');
        setRun(run);
      } catch (problem) {
        if (active) setError(problem.message);
      }
      if (active) timer = setTimeout(poll, 500);
    };
    timer = setTimeout(poll, 300);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [running, setRun]);

  if (!state) {
    return (
      <main className="page">
        {error ? <p className="notice bad" role="alert">{error} <button onClick={load}>Try again</button></p> : <p>Loading…</p>}
      </main>
    );
  }

  const stops = stopsOf(state);
  const shown = stops.some((stop) => stop.id === screen) ? screen : 'api';

  // Screens stay mounted so that unsaved typing survives a change of screen.
  return (
    <>
      <header>
        <div className="bar">
          <a className="brand" href="#api">BugTrail</a>
          <nav aria-label="Steps">
            <ol className="trail">
              {stops.map((stop) => (
                <li key={stop.id} className={stop.done ? 'done' : ''}>
                  <a href={`#${stop.id}`} aria-current={stop.id === shown ? 'step' : undefined}>
                    <span className="blaze" aria-hidden="true" />
                    <span className="stop-name">{stop.name}</span>
                    <span className="stop-note">{stop.note}</span>
                  </a>
                </li>
              ))}
            </ol>
          </nav>
        </div>
      </header>
      <main className="page">
        {error && <p className="notice bad" role="alert">{error}</p>}
        <section hidden={shown !== 'api'}><ApiScreen state={state} setState={setState} rulesDirty={rulesDirty} /></section>
        <section hidden={shown !== 'rules'}><RulesScreen state={state} setState={setState} onDirty={setRulesDirty} /></section>
        <section hidden={shown !== 'run'}><RunScreen state={state} setRun={setRun} rulesDirty={rulesDirty} /></section>
        <section hidden={shown !== 'bugs'}><BugsScreen run={state.run} setRun={setRun} /></section>
      </main>
    </>
  );
}
