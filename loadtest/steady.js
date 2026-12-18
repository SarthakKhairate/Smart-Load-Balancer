// Constant load. Env: BASE, VUS (default 50), DURATION (default 30s), OUT
// To test failover: run with DURATION=60s and close one backend window at ~20s.
import http from 'k6/http';
import { check } from 'k6';
import { BASE, summary } from './lib.js';

export const options = {
  scenarios: { steady: { executor: 'constant-vus', vus: Number(__ENV.VUS || 50), duration: __ENV.DURATION || '30s' } },
  thresholds: { http_req_failed: ['rate<0.01'] },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};
export default function () {
  check(http.get(`${BASE}/lb/hello`), { 'status 200': r => r.status === 200 });
}
export const handleSummary = summary;
