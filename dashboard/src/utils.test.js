import { describe, it, expect } from 'vitest';
import { rpsFrom, pushPoint, sumRequests, tally } from './utils.js';

describe('utils', () => {
  it('computes requests per second', () => {
    expect(rpsFrom({ time: 0, total: 0 }, { time: 2000, total: 10 })).toBe(5);
  });
  it('returns 0 without a previous sample or when totals reset', () => {
    expect(rpsFrom(null, { time: 1000, total: 5 })).toBe(0);
    expect(rpsFrom({ time: 0, total: 50 }, { time: 1000, total: 5 })).toBe(0);
  });
  it('keeps only the newest points', () => {
    expect(pushPoint([1, 2, 3], 4, 3)).toEqual([2, 3, 4]);
  });
  it('sums requests and tallies backends', () => {
    expect(sumRequests([{ requests: 2 }, { requests: 3 }])).toBe(5);
    expect(tally(['a', 'b', 'a', null])).toEqual({ a: 2, b: 1, unknown: 1 });
  });
});
