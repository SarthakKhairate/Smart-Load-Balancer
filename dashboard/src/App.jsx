import { useEffect, useRef, useState } from 'react';
import { LineChart, Line, BarChart, Bar, XAxis, YAxis, Tooltip, Legend, CartesianGrid, ResponsiveContainer } from 'recharts';
import { rpsFrom, pushPoint, sumRequests, tally } from './utils.js';

const CHAOS = [
  { label: 'Slow', params: { latencyMs: 800 } },
  { label: 'Errors', params: { errorRate: 0.5 } },
  { label: 'Kill', params: { down: true } },
  { label: 'Reset', params: {} },
];
const Badge = ({ ok, children }) => <span className={'badge ' + (ok ? 'ok' : 'bad')}>{children}</span>;

export default function App() {
  const [token, setToken] = useState(sessionStorage.getItem('lbToken') || '');
  const [creds, setCreds] = useState({ username: 'admin', password: '' });
  const [servers, setServers] = useState([]);
  const [logs, setLogs] = useState([]);
  const [stats, setStats] = useState([]);
  const [algo, setAlgo] = useState({ current: '', available: [] });
  const [history, setHistory] = useState([]);
  const [url, setUrl] = useState('');
  const [weight, setWeight] = useState(1);
  const [burst, setBurst] = useState(null);
  const [error, setError] = useState('');
  const prev = useRef(null);

  const logout = () => { sessionStorage.removeItem('lbToken'); setToken(''); prev.current = null; setHistory([]); };

  const api = async (path, opts = {}) => {
    const r = await fetch('/api' + path, {
      ...opts, headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token, ...(opts.headers || {}) },
    });
    if (r.status === 401) { logout(); throw new Error('Session expired, please log in again'); }
    if (!r.ok) { const b = await r.json().catch(() => ({})); throw new Error(b.detail || r.statusText); }
    return r.status === 204 ? null : r.json();
  };

  const load = async () => {
    try {
      const [sv, lg, st, al] = await Promise.all([api('/servers'), api('/logs'), api('/stats'), api('/algorithm')]);
      setServers(sv); setLogs(lg); setStats(st); setAlgo(al); setError('');
      const now = { time: Date.now(), total: sumRequests(st) };
      const rps = rpsFrom(prev.current, now); prev.current = now;
      setHistory(h => pushPoint(h, { t: new Date().toLocaleTimeString(), rps }));
    } catch (e) { setError(e.message); }
  };
  useEffect(() => { if (!token) return; load(); const t = setInterval(load, 2000); return () => clearInterval(t); }, [token]);

  const act = async fn => { try { await fn(); setError(''); await load(); } catch (e) { setError(e.message); } };

  const login = async e => {
    e.preventDefault(); setError('');
    const r = await fetch('/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(creds) });
    if (!r.ok) { setError(r.status === 429 ? 'Too many attempts, wait a minute' : 'Invalid username or password'); return; }
    const { token: t } = await r.json();
    sessionStorage.setItem('lbToken', t); setToken(t);
  };

  const addServer = e => { e.preventDefault(); act(async () => { await api('/servers', { method: 'POST', body: JSON.stringify({ url, weight: Number(weight) }) }); setUrl(''); }); };
  const remove = s => window.confirm('Remove ' + s.url + '?') && act(() => api('/servers/' + s.id, { method: 'DELETE' }));
  const drain = s => act(() => api('/servers/' + s.id + '/draining', { method: 'PUT', body: JSON.stringify({ draining: !s.draining }) }));
  const chaos = (s, params) => act(() => api('/servers/' + s.id + '/chaos?' + new URLSearchParams(params), { method: 'POST' }));
  const setAlgorithm = name => act(() => api('/algorithm', { method: 'PUT', body: JSON.stringify({ name }) }));

  const sendBurst = async (n = 30) => {
    const res = await Promise.all(Array.from({ length: n }, () => fetch('/lb/hello').then(r => ({ ok: r.ok, by: r.headers.get('X-Served-By') })).catch(() => ({ ok: false, by: null }))));
    setBurst({ n, failed: res.filter(r => !r.ok).length, counts: tally(res.filter(r => r.ok).map(r => r.by)) });
    load();
  };

  if (!token) {
    return (
      <div className="wrap" style={{ maxWidth: 340, marginTop: 90 }}>
        <div className="card">
          <h2>Load Balancer Admin</h2>
          <form onSubmit={login} className="row" style={{ flexDirection: 'column', alignItems: 'stretch' }}>
            <input placeholder="username" value={creds.username} onChange={e => setCreds({ ...creds, username: e.target.value })} required />
            <input type="password" placeholder="password" value={creds.password} onChange={e => setCreds({ ...creds, password: e.target.value })} required />
            <button className="primary">Log in</button>
          </form>
          {error && <p className="error">{error}</p>}
        </div>
      </div>
    );
  }

  const bars = stats.map(s => ({ name: s.backend.replace(/^https?:\/\//, ''), requests: s.requests, errors: s.errors }));
  const latency = logs.slice().reverse().map(l => ({ t: new Date(l.createdAt).toLocaleTimeString(), ms: l.latencyMs }));
  const healthyCount = servers.filter(s => s.healthy && !s.draining && s.circuit !== 'open').length;

  return (
    <div className="wrap">
      <div className="top"><h1>Load Balancer Dashboard</h1><button onClick={logout}>Log out</button></div>
      {error && <p className="error">{error}</p>}

      <div className="card row">
        <b>{healthyCount} / {servers.length} backends available</b>
        <span className="muted">Algorithm:</span>
        <select value={algo.current} onChange={e => setAlgorithm(e.target.value)}>
          {algo.available.map(a => <option key={a} value={a}>{a}</option>)}
        </select>
        <button className="primary" onClick={() => sendBurst(30)}>Send 30 requests</button>
        {burst && <span>{burst.failed} failed — {Object.entries(burst.counts).map(([k, v]) => k.replace(/^https?:\/\//, '') + ': ' + v).join(' | ')}</span>}
      </div>

      <div className="grid">
        <div className="card"><h2>Throughput (requests/sec)</h2><div className="chart"><ResponsiveContainer width="100%" height="100%">
          <LineChart data={history}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="t" hide /><YAxis allowDecimals={false} /><Tooltip /><Line type="monotone" dataKey="rps" dot={false} isAnimationActive={false} /></LineChart>
        </ResponsiveContainer></div></div>
        <div className="card"><h2>Latency of recent requests (ms)</h2><div className="chart"><ResponsiveContainer width="100%" height="100%">
          <LineChart data={latency}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="t" hide /><YAxis /><Tooltip /><Line type="monotone" dataKey="ms" dot={false} isAnimationActive={false} /></LineChart>
        </ResponsiveContainer></div></div>
        <div className="card"><h2>Requests per backend</h2><div className="chart"><ResponsiveContainer width="100%" height="100%">
          <BarChart data={bars}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="name" /><YAxis allowDecimals={false} /><Tooltip /><Legend /><Bar dataKey="requests" /><Bar dataKey="errors" /></BarChart>
        </ResponsiveContainer></div></div>
      </div>

      <div className="card">
        <h2>Servers</h2>
        <form onSubmit={addServer} className="row" style={{ marginBottom: 10 }}>
          <input value={url} onChange={e => setUrl(e.target.value)} placeholder="http://localhost:8083" required style={{ width: 260 }} />
          <input type="number" min="1" max="100" value={weight} onChange={e => setWeight(e.target.value)} style={{ width: 70 }} title="weight" />
          <button className="primary">Add server</button>
        </form>
        <div className="table-scroll"><table>
          <thead><tr><th>URL</th><th>Status</th><th>Circuit</th><th>Weight</th><th>In-flight</th><th>Failure injection</th><th></th></tr></thead>
          <tbody>{servers.map(s => (
            <tr key={s.id}>
              <td>{s.url}{s.dynamic && <span className="muted"> (self-registered)</span>}</td>
              <td><Badge ok={s.healthy}>{s.healthy ? 'Healthy' : 'Down'}</Badge>{s.draining && <span className="muted"> draining</span>}</td>
              <td><Badge ok={s.circuit === 'closed'}>{s.circuit}</Badge></td>
              <td>{s.weight}</td><td>{s.inflight}</td>
              <td>{CHAOS.map(c => <button key={c.label} className="small" onClick={() => chaos(s, c.params)}>{c.label}</button>)}</td>
              <td><button className="small" onClick={() => drain(s)}>{s.draining ? 'Resume' : 'Drain'}</button><button className="small" onClick={() => remove(s)}>Remove</button></td>
            </tr>))}</tbody>
        </table></div>
      </div>

      <div className="card">
        <h2>Recent requests</h2>
        <div className="table-scroll"><table>
          <thead><tr><th>Time</th><th>Method</th><th>Path</th><th>Backend</th><th>Status</th><th>ms</th></tr></thead>
          <tbody>{logs.map(l => (
            <tr key={l.id}><td>{new Date(l.createdAt).toLocaleTimeString()}</td><td>{l.method}</td><td>{l.path}</td><td>{l.backendUrl}</td><td>{l.status}</td><td>{l.latencyMs}</td></tr>))}</tbody>
        </table></div>
      </div>
    </div>
  );
}
