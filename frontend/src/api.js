// Errors carry `message` for the user and, for rules, `problems` by row.
export async function call(method, path, body) {
  let response;
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error("BugTrail's server didn't answer. Check that run.py is still running.");
  }
  const data = await response.json().catch(() => null);
  if (response.ok) return data;
  const detail = data?.detail;
  const error = new Error(
    typeof detail === 'string' ? detail : detail?.message ?? 'Some values are not valid. Check the fields.',
  );
  error.problems = detail?.problems ?? [];
  throw error;
}
