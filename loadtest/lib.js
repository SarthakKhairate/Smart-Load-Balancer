export const BASE = __ENV.BASE || 'http://localhost:8000';

/** Prints a short summary and writes the key numbers to $OUT (default results/summary.json). */
export function summary(data) {
  const d = data.metrics.http_req_duration.values;
  const out = {
    requests: data.metrics.http_reqs.values.count,
    rps: data.metrics.http_reqs.values.rate,
    p50: d.med, p95: d['p(95)'], p99: d['p(99)'], max: d.max,
    failed: data.metrics.http_req_failed.values.rate,
  };
  const text = JSON.stringify(out, null, 2);
  return { stdout: text + '\n', [__ENV.OUT || 'results/summary.json']: text };
}
