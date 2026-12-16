import { useEffect, useState } from 'react';
import { call } from '../api.js';

export default function ApiScreen({ state, setState, rulesDirty }) {
  const [settings, setSettings] = useState(state.settings);
  const [message, setMessage] = useState(null);
  const [askExample, setAskExample] = useState(false);
  const saved = JSON.stringify(state.settings);
  const dirty = JSON.stringify(settings) !== saved;

  useEffect(() => setSettings(JSON.parse(saved)), [saved]);

  const set = (field) => (event) => {
    setMessage(null);
    setSettings({ ...settings, [field]: event.target.value });
  };

  async function send(method, path, body, done) {
    try {
      const next = await call(method, path, body);
      setState(next);
      setMessage({ text: done });
    } catch (problem) {
      setMessage({ text: problem.message, bad: true });
    }
  }

  async function upload(event) {
    const input = event.target;
    const file = input.files[0];
    if (!file) return;
    let document;
    try {
      document = JSON.parse(await file.text());
    } catch {
      setMessage({ text: `${file.name} isn't valid JSON. Export the API description as JSON, not YAML.`, bad: true });
      input.value = '';
      return;
    }
    input.value = '';
    await send('PUT', '/openapi', document, `${file.name} added.`);
  }

  function loadExample() {
    if (!askExample && (state.api_title || rulesDirty)) {
      setAskExample(true);
      return;
    }
    setAskExample(false);
    send('POST', '/example', undefined, 'Library example loaded.');
  }

  return (
    <div className="narrow">
      <h1>Which API do you want to test?</h1>
      <p className="lead">Use a test copy running on this computer. Tests create and delete data.</p>

      {askExample ? (
        <div className="notice">
          <p>The library example replaces the API file, the address and all your rules.</p>
          <div className="row">
            <button onClick={loadExample}>Replace with the example</button>
            <button onClick={() => setAskExample(false)}>Keep mine</button>
          </div>
        </div>
      ) : (
        <p>First time here? <button className="link" onClick={loadExample}>Load the library example</button></p>
      )}

      <div className="field">
        <label htmlFor="openapi">OpenAPI file</label>
        <p className="hint" id="openapi-hint">OpenAPI 3, in JSON. FastAPI serves it at /openapi.json and springdoc at /v3/api-docs.</p>
        <input id="openapi" type="file" accept=".json,application/json" aria-describedby="openapi-hint" onChange={upload} />
        {state.api_title && <p className="current"><strong>{state.api_title}</strong>, with {state.operations.length} operations</p>}
      </div>

      <form onSubmit={(event) => { event.preventDefault(); send('PUT', '/settings', settings, 'Address saved.'); }}>
        <div className="field">
          <label htmlFor="base-url">Address</label>
          <input id="base-url" value={settings.base_url} onChange={set('base_url')} placeholder="http://127.0.0.1:8001" inputMode="url" required />
        </div>
        <div className="pair">
          <div className="field">
            <label htmlFor="key-header">Key header (optional)</label>
            <input id="key-header" value={settings.key_header} onChange={set('key_header')} placeholder="X-Api-Key" autoComplete="off" />
          </div>
          <div className="field">
            <label htmlFor="key-value">Test key (optional)</label>
            <input id="key-value" value={settings.key_value} onChange={set('key_value')} autoComplete="off" />
          </div>
        </div>
        <div className="field">
          <label htmlFor="reset">Reset operation</label>
          <p className="hint" id="reset-hint">Called before each sequence, so every one starts with the same data.</p>
          <select id="reset" value={settings.reset_operation} onChange={set('reset_operation')} aria-describedby="reset-hint">
            <option value="">None</option>
            {state.operations.filter((op) => !op.id.includes('{')).map((op) => <option key={op.id}>{op.id}</option>)}
          </select>
        </div>
        <div className="row">
          <button className="primary" disabled={!dirty}>Save address</button>
          {state.api_title && state.settings.base_url && !dirty && <a href="#rules">Go to rules</a>}
        </div>
      </form>
      {message && <p className={message.bad ? 'notice bad' : 'notice good'} role={message.bad ? 'alert' : 'status'}>{message.text}</p>}
    </div>
  );
}
