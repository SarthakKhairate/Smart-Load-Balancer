// Load + automatic failure injection: at 15s backend #1 is switched to "down" (HTTP 503), at 40s it is reset.
// Env: BASE, ADMIN_PASSWORD (required), OUT
// Note: a backend that answers 503 is not retried (only connect failures are), so expect a SMALL number of errors
// until its circuit breaker opens. Killing the process instead (connection refused) is retried for GETs.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE, summary } from './lib.js';

export const options = {
  scenarios: {
    load: { executor: 'constant-vus', vus: 50, duration: '60s', exec: 'load' },
    chaos: { executor: 'per-vu-iterations', vus: 1, iterations: 1, startTime: '15s', exec: 'chaos' },
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  const login = http.post(`${BASE}/api/auth/login`, JSON.stringify({ username: 'admin', password: __ENV.ADMIN_PASSWORD }), { headers: { 'Content-Type': 'application/json' } });
  if (login.status !== 200) throw new Error('login failed: ' + login.status);
  const headers = { Authorization: 'Bearer ' + login.json('token') };
  const servers = http.get(`${BASE}/api/servers`, { headers }).json();
  return { headers, id: servers[0].id };
}
export function load() { check(http.get(`${BASE}/lb/hello`), { 'status 200': r => r.status === 200 }); }
export function chaos(d) {
  http.post(`${BASE}/api/servers/${d.id}/chaos?down=true`, null, { headers: d.headers });
  sleep(25);
  http.post(`${BASE}/api/servers/${d.id}/chaos`, null, { headers: d.headers });
}
export const handleSummary = summary;
