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
    throw new Error("BugTrail's server didn't answer. Check that it's still running.");
  }
  const data = await response.json().catch(() => null);
  if (response.ok) return data;
  const error = new Error(data?.problems ? data.message : `BugTrail's server answered ${response.status}. See its log.`);
  error.problems = data?.problems ?? [];
  throw error;
}
