import { useEffect, useRef, useState } from 'react';
import { call } from '../api.js';

const EMPTY = {
  action: '', operation: '', allowed_when: '', changes: '',
  success_status: 200, error_status: 409, error_code: '',
};

let nextKey = 0;
const withKeys = (rules) => rules.map((rule) => ({ ...rule, key: nextKey++ }));
const withoutKeys = (rows) => rows.map(({ key, ...rule }) => rule);

export default function RulesScreen({ state, setState, onDirty }) {
  const [rows, setRows] = useState(() => withKeys(state.rules));
  const [problems, setProblems] = useState([]);
  const [message, setMessage] = useState(null);
  const addedKey = useRef(null);
  const saved = JSON.stringify(state.rules);
  const dirty = JSON.stringify(withoutKeys(rows)) !== saved;

  useEffect(() => {
    setRows(withKeys(JSON.parse(saved)));
    setProblems([]);
  }, [saved]);
  useEffect(() => onDirty(dirty), [dirty, onDirty]);
  useEffect(() => {
    if (addedKey.current === null) return;
    document.getElementById(`action-${addedKey.current}`)?.focus();
    addedKey.current = null;
  }, [rows]);

  function edit(index, field, value) {
    setMessage(null);
    setProblems(problems.filter((problem) => problem.row !== index || problem.field !== field));
    setRows(rows.map((row, at) => (at === index ? { ...row, [field]: value } : row)));
  }

  function add() {
    const last = rows.at(-1);
    const [row] = withKeys([{ ...EMPTY, action: last?.action ?? '', operation: last?.operation ?? '', success_status: last?.success_status ?? 200 }]);
    addedKey.current = row.key;
    setMessage(null);
    setRows([...rows, row]);
  }

  function remove(index) {
    setMessage(null);
    setProblems([]);
    setRows(rows.filter((_, at) => at !== index));
  }

  async function save() {
    try {
      setState(await call('PUT', '/rules', withoutKeys(rows)));
      setProblems([]);
      setMessage({ text: 'Rules saved.' });
    } catch (problem) {
      setProblems(problem.problems ?? []);
      setMessage({ text: problem.message, bad: true });
    }
  }

  if (!state.operations.length) {
    return (
      <div className="narrow">
        <h1>What should the API allow?</h1>
        <p className="lead">Rules are linked to the operations of your API, so add its file first.</p>
        <a className="button primary" href="#api">Add the API file</a>
      </div>
    );
  }

  const known = state.operations.map((op) => op.id);

  function control(index, field, label, Tag = 'input', extra = {}) {
    const row = rows[index];
    const id = `${field}-${row.key}`;
    const problem = problems.find((item) => item.row === index && item.field === field);
    const number = extra.type === 'number';
    return (
      <div className="cell-field">
        <label htmlFor={id}>{label}</label>
        <Tag
          id={id}
          value={row[field]}
          aria-invalid={Boolean(problem)}
          aria-describedby={problem ? `${id}-problem` : undefined}
          onChange={(event) => edit(index, field, number ? Number(event.target.value) : event.target.value)}
          {...extra}
        />
        {problem && <p className="problem" id={`${id}-problem`}>{problem.message}</p>}
      </div>
    );
  }

  return (
    <>
      <h1>What should the API allow?</h1>
      <p className="lead">Write one condition per rule. An action with several conditions gets several rules.</p>
      {rows.length === 0 && <p className="notice">No rules yet. Add the first one, such as “a student can have fewer than 3 active loans”.</p>}
      <ol className="rules">
        {rows.map((row, index) => (
          <li key={row.key}>
            <div>
              {control(index, 'action', 'Action', 'input', { placeholder: 'Borrow book' })}
              {control(index, 'operation', 'Operation', 'select', {
                children: [
                  <option key="" value="">Choose one</option>,
                  ...(row.operation && !known.includes(row.operation) ? [<option key="missing" value={row.operation}>{row.operation} (not in this API)</option>] : []),
                  ...known.map((id) => <option key={id}>{id}</option>),
                ],
              })}
            </div>
            {control(index, 'allowed_when', 'Allowed when', 'textarea', { rows: 3, placeholder: 'active loans of the student < 3' })}
            {control(index, 'changes', 'What changes', 'textarea', { rows: 3, placeholder: 'active loans of the student + 1' })}
            <div className="answers">
              {control(index, 'success_status', 'If allowed', 'input', { type: 'number', min: 100, max: 599 })}
              {control(index, 'error_status', 'If not', 'input', { type: 'number', min: 100, max: 599 })}
              {control(index, 'error_code', 'Error code', 'input', { placeholder: 'LOAN_LIMIT' })}
            </div>
            <button className="link remove" onClick={() => remove(index)} aria-label={`Remove rule ${index + 1}, ${row.action || 'unnamed'}`}>Remove</button>
          </li>
        ))}
      </ol>
      <div className="row sticky">
        <button onClick={add}>Add rule</button>
        <button className="primary" onClick={save} disabled={!dirty}>Save rules</button>
        {dirty && <button className="link" onClick={() => { setRows(withKeys(state.rules)); setProblems([]); setMessage(null); }}>Discard changes</button>}
        <span role={message?.bad ? 'alert' : 'status'} className={message?.bad ? 'problem' : ''}>{message?.text ?? (dirty ? 'You have unsaved changes.' : '')}</span>
      </div>
    </>
  );
}
