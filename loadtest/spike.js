// Sudden traffic spike: 10 -> 300 virtual users -> back down.
import http from 'k6/http';
import { check } from 'k6';
import { BASE, summary } from './lib.js';

export const options = {
  scenarios: { spike: { executor: 'ramping-vus', startVUs: 10, stages: [
    { duration: '10s', target: 10 }, { duration: '10s', target: 300 }, { duration: '30s', target: 300 }, { duration: '10s', target: 10 }, { duration: '10s', target: 10 } ] } },
  thresholds: { http_req_failed: ['rate<0.05'], http_req_duration: ['p(95)<1500'] },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};
export default function () { check(http.get(`${BASE}/lb/hello`), { 'status 200': r => r.status === 200 }); }
export const handleSummary = summary;
