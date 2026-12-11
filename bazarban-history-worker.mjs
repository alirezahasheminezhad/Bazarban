// Cloudflare Worker: Bazarban price-history API (BazarbanHistory.html dashboard backend).
// Secret (Cloudflare → Workers & Pages → bazarban-history → Settings → Variables and Secrets):
//   HIST_TOKEN  required — Bearer token the dashboard UI must send on every request.
// Bindings: DB (D1 database). Cron: every 5 minutes, reads the bot's published data.json/config.json
// and config.json from GitHub (raw.githubusercontent.com) and stores each source's value with its
// exact timestamp — the bot itself never kept per-source history.
// Synced from the live deployment on Cloudflare; edit here and redeploy via Dashboard, or vice versa.

const RAW = 'https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/';
const CORS = {'access-control-allow-origin': '*', 'access-control-allow-headers': 'authorization,content-type', 'access-control-allow-methods': 'GET,POST,OPTIONS', 'access-control-max-age': '86400'};
const J = (d, s = 200) => new Response(JSON.stringify(d), {status: s, headers: {'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', ...CORS}});
const eq = (a, b) => { if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false; let d = 0; for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i); return d === 0; };
const num = x => { const n = typeof x === 'number' ? x : parseFloat(x); return Number.isFinite(n) ? n : null; };
const mean = a => a.length ? a.reduce((s, x) => s + x, 0) / a.length : null;
const median = a => { const b = [...a].sort((x, y) => x - y), m = b.length >> 1; return b.length % 2 ? b[m] : (b[m - 1] + b[m]) / 2; };
const trim = v => { if (v.length < 2) return v; const m = median(v), k = v.filter(x => Math.abs(x / m - 1) <= 0.05); return k.length ? k : v; };
const TZ = "'+210 minutes'";
function computeFinal(fx, cfg) {
  const raw = cfg && cfg.fx && typeof cfg.fx === 'object' ? cfg.fx : {};
  const s = {};
  for (const k of ['usd', 'usdt', 'aed', 'btc', 'aed_in_usd', 'aed_in_usdt', 'btc_in_usd', 'btc_in_usdt']) s[k] = typeof raw[k] === 'boolean' ? raw[k] : true;
  const f = raw.aed_factor; s.aed_factor = typeof f === 'number' && f >= 3 && f <= 4.5 ? f : 3.6725;
  const off = new Set(cfg && Array.isArray(cfg.off) ? cfg.off : []);
  const live = (g, rows) => { const seen = new Map(); for (const x of rows || []) if (!off.has(`fx|${g}|${x.s}`) && x.v > 0 && !seen.has(x.s)) seen.set(x.s, x.v); return trim([...seen.values()]); };
  const items = {}; for (const i of fx.items || []) items[i.id] = i.sources;
  const aedAvg = mean(s.aed ? live('aed', items.aed) : []), aedVal = aedAvg ? aedAvg * s.aed_factor : null;
  const btc = fx.btc || {}, ia = mean(s.btc ? live('btc_irt', btc.toman) : []), ua = mean(s.btc ? live('btc_usd', btc.usd) : []);
  const btcVal = ia && ua ? ia / ua : null;
  const o = {aed_avg: aedAvg, aed_val: aedVal, btc_irt: ia, btc_usd: ua, btc_val: btcVal};
  for (const cur of ['usd', 'usdt']) {
    const d = s[cur] ? live(cur, items[cur]) : [], e = [];
    if (s[cur] && s['aed_in_' + cur] && aedVal) e.push(aedVal);
    if (s[cur] && s['btc_in_' + cur] && btcVal) e.push(btcVal);
    o[cur + '_direct'] = mean(d); o[cur + '_avg'] = mean(d.concat(e));
  }
  const est = {usd: o.usd_direct, usdt: o.usdt_direct, aed: aedVal, btc: btcVal};
  const le = Object.entries(est).filter(([, v]) => v), med = le.length ? median(le.map(x => x[1])) : null;
  const dropped = le.filter(([, v]) => Math.abs(v / med - 1) > 0.05).map(x => x[0]);
  let kept = le.filter(([k]) => !dropped.includes(k)).map(x => x[1]);
  if (!kept.length) kept = le.map(x => x[1]);
  o.rate = mean(kept); o.dropped = dropped.join(','); o.spread = le.length > 1 ? Math.max(...le.map(x => x[1])) / Math.min(...le.map(x => x[1])) - 1 : null;
  return o;
}
const ins = (db, table, cols, rows, verb = 'INSERT OR IGNORE') => {
  const per = Math.max(1, Math.floor(95 / cols.length)), out = [], ph = '(' + cols.map(() => '?').join(',') + ')';
  for (let i = 0; i < rows.length; i += per) { const ch = rows.slice(i, i + per); out.push(db.prepare(`${verb} INTO ${table}(${cols.join(',')}) VALUES ${ch.map(() => ph).join(',')}`).bind(...ch.flat())); }
  return out;
};
const run = async (db, st) => { for (let i = 0; i < st.length; i += 40) await db.batch(st.slice(i, i + 40)); return st.length; };
const getJ = async (url) => { const r = await fetch(url + (url.includes('?') ? '&' : '?') + 't=' + Date.now()); if (!r.ok) throw new Error(url + ' ' + r.status); return r.json(); };
const FINAL_COLS = ['ts', 'rate', 'ra', 'aed_avg', 'aed_val', 'btc_irt', 'btc_usd', 'btc_val', 'usd_direct', 'usd_avg', 'usdt_direct', 'usdt_avg', 'dropped', 'spread'];
async function ingest(db, d, cfg) {
  const st = [], log = [];
  const fx = d.fx, ts = fx && fx.updated;
  if (ts && !(await db.prepare('SELECT 1 FROM fxagg WHERE ts=? LIMIT 1').bind(ts).first())) {
    const items = fx.items || [];
    st.push(...ins(db, 'fxagg', ['ts', 'item', 'avg', 'conf', 'n', 'k'], items.map(i => [ts, i.id, num(i.avg), num(i.conf), num(i.n), num(i.k)])));
    st.push(...ins(db, 'fx', ['ts', 'item', 'src', 'v', 'ok'], items.flatMap(i => (i.sources || []).map(s => [ts, i.id, String(s.s), num(s.v), s.ok ? 1 : 0]))));
    st.push(...ins(db, 'items', ['id', 'name', 'unit'], items.map(i => [i.id, i.name || i.id, i.unit || null])));
    const known = new Set(((await db.prepare('SELECT item,src FROM src_meta').all()).results || []).map(r => r.item + '|' + r.src));
    const fresh = items.flatMap(i => (i.sources || []).map(s => [i.id, String(s.s)])).filter(([a, b]) => !known.has(a + '|' + b));
    const b = fx.btc || {}, btcRows = [];
    for (const kind of ['toman', 'usd']) for (const s of b[kind] || []) { btcRows.push([ts, kind, String(s.s), num(s.v)]); if (!known.has('btc_' + kind + '|' + s.s)) fresh.push(['btc_' + kind, String(s.s)]); }
    st.push(...ins(db, 'btc', ['ts', 'kind', 'src', 'v'], btcRows));
    st.push(...ins(db, 'src_meta', ['item', 'src', 'first_ts'], fresh.map(([a, c]) => [a, c, ts])));
    const f = computeFinal(fx, cfg);
    st.push(...ins(db, 'final', FINAL_COLS, [[ts, f.rate, num(d.usd_toman), f.aed_avg, f.aed_val, f.btc_irt, f.btc_usd, f.btc_val, f.usd_direct, f.usd_avg, f.usdt_direct, f.usdt_avg, f.dropped, f.spread]]));
    log.push('fx ' + ts);
  }
  if (d.updated) {
    st.push(...ins(db, 'spice', ['ts', 't_usd', 'p_usd', 'usd_toman', 'inr_usd', 't_inr', 'p_inr', 't_contract', 'p_contract', 'rate'],
      [[d.updated, num(d.usd_per_ton), num(d.pepper_usd_per_ton), num(d.usd_toman), num(d.inr_to_usd), num(d.turmeric_source_price_value), num(d.pepper_source_price_value), d.turmeric_contract || null, d.pepper_contract || null, null]]));
    const h = (d.history || []).slice(-1)[0];
    if (h && h.t) st.push(...ins(db, 'spice', ['ts', 't_usd', 'p_usd', 'usd_toman', 'rate'], [[h.t, num(h.p), num(h.b), num(h.ra), num(h.r)]]));
    log.push('spice ' + d.updated);
  }
  const w = d.world || {}, seen = w.updated || d.updated, wr = [];
  for (const it of ((w.arm_pk || {}).items || [])) wr.push(['arm_pk', it.commodity + (it.outlier ? ' (دورافتاده)' : ''), it.market_fa || it.market || '', it.date || '', num(it.kg_min), num(it.kg_max), 'PKR/kg', seen]);
  for (const it of ((w.govi || {}).items || [])) wr.push(['govi', it.spice || it.name, it.market_fa || it.market || '', it.date || '', num(it.min), num(it.max), 'LKR/kg', seen]);
  for (const [k, v] of Object.entries(w)) if (!['updated', 'arm_pk', 'govi'].includes(k) && v && Array.isArray(v.items)) for (const it of v.items) wr.push([k, String(it.name || it.commodity || it.spice || k), String(it.market_fa || it.market || ''), String(it.date || ''), num(it.min ?? it.low ?? it.price), num(it.max ?? it.high ?? it.price), String(it.unit || ''), seen]);
  if (wr.length) st.push(...ins(db, 'world', ['src', 'name', 'market', 'date', 'vmin', 'vmax', 'unit', 'seen'], wr));
  const hp = d.fx_health || {}, prev = new Map(((await db.prepare("SELECT k,v FROM kv WHERE k LIKE 'h|%'").all()).results || []).map(r => [r.k.slice(2), r.v]));
  const flips = [], kvs = [];
  for (const [k, v] of Object.entries(hp)) { const cur = v && v.worked ? '1' : '0'; if (prev.get(k) !== cur) { kvs.push(['h|' + k, cur]); if (prev.has(k)) flips.push([ts || d.updated, k, +cur]); } }
  if (kvs.length) st.push(...ins(db, 'kv', ['k', 'v'], kvs, 'INSERT OR REPLACE'));
  if (flips.length) st.push(...ins(db, 'health_flip', ['ts', 'key', 'worked'], flips));
  if (st.length) st.push(...ins(db, 'kv', ['k', 'v'], [['last_ingest', new Date().toISOString()], ['last_ingest_ts', ts || d.updated || '']], 'INSERT OR REPLACE'));
  await run(db, st);
  return {statements: st.length, log};
}
async function backfill(db, hist, d) {
  const st = [], rows = [], agg = [];
  for (const e of hist) {
    if (!e || !e.t) continue;
    const a = e.aed || {}, b = e.btc || {}, u = e.usd || {}, t = e.usdt || {};
    rows.push([e.t, num(e.rate), null, num(a.avg), num(a.value), num(b.irt_avg), num(b.usd_avg), num(b.value), num(u.direct_avg), num(u.avg), num(t.direct_avg), num(t.avg), (e.dropped || []).join ? (e.dropped || []).join(',') : '', null]);
    if (u.direct_avg) agg.push([e.t, 'usd', num(u.direct_avg), null, num(u.direct_n), null]);
    if (t.direct_avg) agg.push([e.t, 'usdt', num(t.direct_avg), null, num(t.direct_n), null]);
    if (a.avg) agg.push([e.t, 'aed', num(a.avg), null, num(a.n), null]);
  }
  st.push(...ins(db, 'final', FINAL_COLS, rows), ...ins(db, 'fxagg', ['ts', 'item', 'avg', 'conf', 'n', 'k'], agg));
  const sp = (d && d.history || []).map(h => [h.t, num(h.p), num(h.b), num(h.ra), num(h.r)]);
  if (sp.length) st.push(...ins(db, 'spice', ['ts', 't_usd', 'p_usd', 'usd_toman', 'rate'], sp));
  st.push(...ins(db, 'kv', ['k', 'v'], [['backfill', new Date().toISOString()]], 'INSERT OR REPLACE'));
  await run(db, st);
  return {final: rows.length, agg: agg.length, spice: sp.length};
}
async function collect(env) {
  const db = env.DB;
  const d = await getJ(RAW + 'data/data.json');
  let cfg = {}; try { cfg = await getJ(RAW + 'main/config.json'); } catch {}
  const r = await ingest(db, d, cfg);
  if (!(await db.prepare("SELECT 1 FROM kv WHERE k='backfill'").first())) {
    try { r.backfill = await backfill(db, await getJ(RAW + 'data/fx_history.json'), d); }
    catch (e) { await db.prepare("INSERT OR REPLACE INTO kv(k,v) VALUES('backfill_err',?)").bind(String(e).slice(0, 300)).run(); r.backfill_err = String(e); }
  }
  return r;
}
const all = async (db, sql, ...p) => ((await db.prepare(sql).bind(...p).all()).results) || [];
const first = (db, sql, ...p) => db.prepare(sql).bind(...p).first();
const P = q => ({
  item: q.get('item') || 'usd', src: q.get('src') || 'avg', from: q.get('from') || '0000', to: q.get('to') || '9999',
  bucket: q.get('bucket') || 'raw', order: q.get('order') === 'asc' ? 'ASC' : 'DESC',
  limit: Math.max(1, Math.min(+q.get('limit') || 1000, 5000)), offset: Math.max(0, +q.get('offset') || 0),
});
const BK = {hour: `strftime('%Y-%m-%d %H', ts, ${TZ})`, day: `strftime('%Y-%m-%d', ts, ${TZ})`};
async function series(db, q) {
  const p = P(q), bk = BK[p.bucket];
  if (p.src === 'avg') {
    if (!bk) return {rows: await all(db, `SELECT ts,avg v,conf,n,k FROM fxagg WHERE item=? AND ts>=? AND ts<=? ORDER BY ts ${p.order} LIMIT ? OFFSET ?`, p.item, p.from, p.to, p.limit, p.offset)};
    return {rows: await all(db, `SELECT ${bk} b,MIN(ts) ts,AVG(avg) v,MIN(avg) lo,MAX(avg) hi,COUNT(*) c FROM fxagg WHERE item=? AND ts>=? AND ts<=? GROUP BY b ORDER BY b ${p.order} LIMIT ? OFFSET ?`, p.item, p.from, p.to, p.limit, p.offset)};
  }
  if (!bk) return {rows: await all(db, `SELECT ts,v,ok FROM fx WHERE item=? AND src=? AND ts>=? AND ts<=? ORDER BY ts ${p.order} LIMIT ? OFFSET ?`, p.item, p.src, p.from, p.to, p.limit, p.offset)};
  return {rows: await all(db, `SELECT ${bk} b,MIN(ts) ts,AVG(v) v,MIN(v) lo,MAX(v) hi,COUNT(*) c,SUM(ok) okn FROM fx WHERE item=? AND src=? AND ts>=? AND ts<=? AND ok=1 GROUP BY b ORDER BY b ${p.order} LIMIT ? OFFSET ?`, p.item, p.src, p.from, p.to, p.limit, p.offset)};
}
async function matrix(db, q) {
  const p = P(q), lim = Math.min(p.limit, 1000), btc = p.item.startsWith('btc_');
  const kind = p.item.slice(4);
  const runs = btc
    ? await all(db, `SELECT DISTINCT ts FROM btc WHERE kind=? AND ts>=? AND ts<=? ORDER BY ts ${p.order} LIMIT ? OFFSET ?`, kind, p.from, p.to, lim, p.offset)
    : await all(db, `SELECT ts,avg,conf,n,k FROM fxagg WHERE item=? AND ts>=? AND ts<=? ORDER BY ts ${p.order} LIMIT ? OFFSET ?`, p.item, p.from, p.to, lim, p.offset);
  const total = (await first(db, btc ? 'SELECT COUNT(DISTINCT ts) c FROM btc WHERE kind=? AND ts>=? AND ts<=?' : 'SELECT COUNT(*) c FROM fxagg WHERE item=? AND ts>=? AND ts<=?', btc ? kind : p.item, p.from, p.to)).c;
  if (!runs.length) return {sources: [], rows: [], total};
  const lo = runs.reduce((a, r) => r.ts < a ? r.ts : a, runs[0].ts), hi = runs.reduce((a, r) => r.ts > a ? r.ts : a, runs[0].ts);
  const cells = btc ? await all(db, 'SELECT ts,src,v,1 ok FROM btc WHERE kind=? AND ts>=? AND ts<=?', kind, lo, hi) : await all(db, 'SELECT ts,src,v,ok FROM fx WHERE item=? AND ts>=? AND ts<=?', p.item, lo, hi);
  const by = new Map(runs.map(r => [r.ts, {ts: r.ts, avg: r.avg ?? null, conf: r.conf ?? null, n: r.n ?? null, k: r.k ?? null, vals: {}}]));
  const srcs = new Set();
  for (const c of cells) { const r = by.get(c.ts); if (r) { r.vals[c.src] = c.ok ? c.v : null; srcs.add(c.src); } }
  return {sources: [...srcs].sort(), rows: runs.map(r => by.get(r.ts)), total};
}
async function snapshot(db, q) {
  const at = q.get('ts') || new Date().toISOString();
  const run = await first(db, 'SELECT MAX(ts) t FROM fxagg WHERE ts<=?', at);
  const nxt = await first(db, 'SELECT MIN(ts) t FROM fxagg WHERE ts>?', at);
  if (!run || !run.t) return {requested: at, run: null, next: nxt && nxt.t || null};
  const t = run.t, names = Object.fromEntries((await all(db, 'SELECT id,name,unit FROM items')).map(i => [i.id, i]));
  const agg = await all(db, 'SELECT item,avg,conf,n,k FROM fxagg WHERE ts=?', t), cells = await all(db, 'SELECT item,src,v,ok FROM fx WHERE ts=?', t);
  const items = agg.map(a => ({id: a.item, name: (names[a.item] || {}).name || a.item, unit: (names[a.item] || {}).unit || null, avg: a.avg, conf: a.conf, n: a.n, k: a.k, sources: cells.filter(c => c.item === a.item).map(c => ({s: c.src, v: c.v, ok: !!c.ok}))}));
  return {
    requested: at, run: t, next: nxt && nxt.t || null, items,
    btc: await all(db, 'SELECT kind,src,v FROM btc WHERE ts=?', t),
    final: await first(db, 'SELECT * FROM final WHERE ts<=? ORDER BY ts DESC LIMIT 1', at),
    spice: await first(db, 'SELECT * FROM spice WHERE ts<=? AND t_usd IS NOT NULL ORDER BY ts DESC LIMIT 1', at),
  };
}
async function simple(db, table, q, cols, bcols) {
  const p = P(q), bk = BK[p.bucket];
  if (!bk) return {rows: await all(db, `SELECT * FROM ${table} WHERE ts>=? AND ts<=? ORDER BY ts ${p.order} LIMIT ? OFFSET ?`, p.from, p.to, p.limit, p.offset), total: (await first(db, `SELECT COUNT(*) c FROM ${table} WHERE ts>=? AND ts<=?`, p.from, p.to)).c};
  return {rows: await all(db, `SELECT ${bk} b,MIN(ts) ts,COUNT(*) c,${bcols.map(c => `AVG(${c}) ${c},MIN(${c}) ${c}_lo,MAX(${c}) ${c}_hi`).join(',')} FROM ${table} WHERE ts>=? AND ts<=? GROUP BY b ORDER BY b ${p.order} LIMIT ? OFFSET ?`, p.from, p.to, p.limit, p.offset)};
}
async function meta(db) {
  const items = await all(db, 'SELECT id,name,unit FROM items ORDER BY id');
  const srcs = await all(db, 'SELECT item,src,first_ts FROM src_meta ORDER BY item,src');
  const kv = Object.fromEntries((await all(db, "SELECT k,v FROM kv WHERE k NOT LIKE 'h|%'")).map(r => [r.k, r.v]));
  const c = async (t, col = 'ts') => first(db, `SELECT COUNT(*) n,MIN(${col}) a,MAX(${col}) b FROM ${t}`);
  return {items, sources: srcs, kv, counts: {fxagg: await c('fxagg'), final: await c('final'), spice: await c('spice'), world: await c('world', 'seen')}, flips: await all(db, 'SELECT ts,key,worked FROM health_flip ORDER BY ts DESC LIMIT 100'), now: new Date().toISOString()};
}
const handler = {
  async scheduled(ev, env, ctx) { ctx.waitUntil(collect(env).catch(e => env.DB.prepare("INSERT OR REPLACE INTO kv(k,v) VALUES('last_error',?)").bind(new Date().toISOString() + ' ' + String(e).slice(0, 300)).run())); },
  async fetch(req, env) {
    if (req.method === 'OPTIONS') return new Response(null, {status: 204, headers: CORS});
    if (!env.HIST_TOKEN || !eq(req.headers.get('authorization') || '', 'Bearer ' + env.HIST_TOKEN)) return J({error: 'forbidden'}, 403);
    const u = new URL(req.url), q = u.searchParams, db = env.DB;
    try {
      switch (u.pathname) {
        case '/meta': return J(await meta(db));
        case '/series': return J(await series(db, q));
        case '/matrix': return J(await matrix(db, q));
        case '/snapshot': return J(await snapshot(db, q));
        case '/final': return J(await simple(db, 'final', q, null, ['rate', 'aed_val', 'btc_val', 'usd_direct', 'usdt_direct']));
        case '/spice': return J(await simple(db, 'spice', q, null, ['t_usd', 'p_usd', 'usd_toman']));
        case '/world': { const p = P(q); return J({rows: await all(db, `SELECT * FROM world WHERE seen>=? AND seen<=? AND (?='avg' OR src=?) ORDER BY seen ${p.order},name LIMIT ? OFFSET ?`, p.from, p.to, p.src, p.src, p.limit, p.offset)}); }
        case '/sources': { const p = P(q); return J({rows: await all(db, 'SELECT src,COUNT(*) n,SUM(ok) okn,MIN(CASE WHEN ok=1 THEN v END) lo,MAX(CASE WHEN ok=1 THEN v END) hi,AVG(CASE WHEN ok=1 THEN v END) av,MIN(ts) a,MAX(ts) b FROM fx WHERE item=? AND ts>=? AND ts<=? GROUP BY src ORDER BY src', p.item, p.from, p.to)}); }
        case '/health': { let live = {}; try { live = (await getJ(RAW + 'data/data.json')).fx_health || {}; } catch {} return J({live, flips: await all(db, 'SELECT ts,key,worked FROM health_flip ORDER BY ts DESC LIMIT 200')}); }
        case '/admin/collect': return J(await collect(env));
      }
    } catch (e) { return J({error: String(e).slice(0, 300)}, 500); }
    return J({error: 'not found'}, 404);
  },
};

export default handler;
