/** Requests/second between two samples {time (ms), total}. Never negative (totals reset when a server is removed). */
export function rpsFrom(prev, now) {
  if (!prev) return 0;
  const dt = (now.time - prev.time) / 1000;
  if (dt <= 0) return 0;
  return Math.max(0, Math.round(((now.total - prev.total) / dt) * 10) / 10);
}
/** Appends a point and keeps only the newest `max` points. */
export function pushPoint(arr, point, max = 60) {
  const next = [...arr, point];
  return next.length > max ? next.slice(next.length - max) : next;
}
export const sumRequests = stats => stats.reduce((a, s) => a + s.requests, 0);
/** Counts how often each backend answered, from a list of X-Served-By values. */
export function tally(values) {
  return values.reduce((acc, v) => { const k = v || 'unknown'; acc[k] = (acc[k] || 0) + 1; return acc; }, {});
}
