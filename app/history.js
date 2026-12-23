/* تاریخچه‌ی قیمت به تقویم شمسی — یک منبع برای سایت و اپ اندروید.
   استفاده: Hx.mount(element)  ·  داده: price_history.json از شاخه‌ی data (روزانه: باز/بسته/کم/زیاد/میانگین + ساعتی ۷ روز اخیر) */
(() => {
const SRC = 'https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/data/price_history.json';
const METRICS = [
  ['rate', 'دلار نهایی', 'تومان'], ['est_avg', 'میانگین ۴ دلار', 'تومان'], ['est_usd', 'دلار مستقیم', 'تومان'], ['est_usdt', 'تتر مستقیم', 'تومان'], ['est_aed', 'دلار از درهم', 'تومان'], ['est_btc', 'دلار از بیت‌کوین', 'تومان'], ['usd', 'دلار', 'تومان'], ['usdt', 'تتر', 'تومان'], ['gold', 'طلا', 'تومان'],
  ['coin', 'سکه', 'تومان'], ['btc_irt', 'بیت‌کوین (تومان)', 'تومان'], ['btc_usd', 'بیت‌کوین (دلار)', 'دلار'], ['aed', 'درهم', 'تومان'], ['afn', 'افغانی', 'تومان'], ['pkr', 'روپیه پاکستان', 'تومان'],
  ['brent', 'نفت برنت', 'دلار'], ['turmeric', 'زردچوبه مبدأ', 'دلار / تن'], ['pepper', 'فلفل سیاه مبدأ', 'دلار / تن']];
const RANGES = [['h', 'ساعتی (۷ روز)'], ['7', '۷ روز'], ['30', '۳۰ روز'], ['all', 'همه']];

const fa = (n, d = 0) => (n == null || !isFinite(n)) ? '—' : Number(n).toLocaleString('fa-IR', { maximumFractionDigits: d });
const tz = { timeZone: 'Asia/Tehran' };
const F_NUM = new Intl.DateTimeFormat('fa-IR-u-ca-persian', { ...tz, year: 'numeric', month: '2-digit', day: '2-digit' });
const F_LONG = new Intl.DateTimeFormat('fa-IR-u-ca-persian', { ...tz, weekday: 'long', day: 'numeric', month: 'long' });
// کلید روز به وقت تهران است؛ ظهر را می‌گیریم تا تبدیل منطقه‌ی زمانی روز را عوض نکند. shortcut: ایران ساعت تابستانی ندارد (+۳:۳۰ ثابت)
const dateOf = k => new Date(k.slice(0, 10) + 'T12:00:00+03:30');
const lsGet = () => { try { return JSON.parse(localStorage.getItem('hx_cache')); } catch { return null; } };

const css = `
.hx{display:grid;gap:14px;font-family:inherit;color:var(--ink)}
.hx *{box-sizing:border-box}
.hx-chips{display:flex;gap:8px;overflow-x:auto;padding:2px 0 6px;scrollbar-width:none}
.hx-chips::-webkit-scrollbar{display:none}
.hx button{font:inherit;cursor:pointer}
.hx-chips button,.hx-seg button{flex:none;min-height:40px;padding:0 14px;border-radius:99px;border:1px solid var(--line);background:var(--surface,#fff);color:var(--mute);font-size:13px;font-weight:500}
.hx-chips button[aria-pressed=true]{background:var(--acc);border-color:var(--acc);color:var(--acc-ink,#fff)}
.hx-seg{display:flex;gap:6px;flex-wrap:wrap}
.hx-seg button{min-height:36px;font-size:12.5px;border-radius:10px}
.hx-seg button[aria-pressed=true]{background:var(--ink);border-color:var(--ink);color:var(--surface,#fff)}
.hx-st{display:grid;grid-template-columns:repeat(2,1fr);gap:8px}
.hx-st div{background:var(--surface2,var(--card,#f5f8fc));border-radius:14px;padding:10px 12px;display:grid;gap:0}
.hx-st small{font-size:11.5px;color:var(--mute)}
.hx-st b{font-size:16px;font-weight:700;overflow-wrap:anywhere}
.hx-ch{width:100%;height:auto;max-height:230px;direction:ltr;display:block}
.hx-list{display:grid;border:1px solid var(--line);border-radius:16px;overflow:hidden;max-height:520px;overflow-y:auto}
.hx-row{width:100%;text-align:start;background:none;border:0;color:inherit;display:grid;grid-template-columns:1fr auto;gap:1px 12px;padding:11px 14px;border-bottom:1px solid var(--line);align-items:center}
.hx-row:last-child{border-bottom:0}
.hx-row.has{cursor:pointer}.hx-row.has:active,.hx-row[aria-expanded=true]{background:var(--surface2,var(--card,#f5f8fc))}
.hx-row .d i{font-style:normal;color:var(--acc);font-size:11px;margin-inline-start:8px}
.hx-det{background:var(--surface2,var(--card,#f5f8fc));padding:4px 14px 12px;border-bottom:1px solid var(--line)}
.hx-det .t{font-size:12px;color:var(--mute);padding:8px 0 4px}
.hx-sr{padding:8px 0;border-bottom:1px dashed var(--line);display:grid;grid-template-columns:1fr auto;gap:0 10px;font-size:13px}
.hx-sr:last-of-type{border-bottom:0}
.hx-sr b{font-weight:700;font-size:14px;text-align:end}
.hx-sr .nm{overflow-wrap:anywhere;direction:ltr;text-align:start}
.hx-sr .s{grid-column:1/-1;font-size:11.5px;color:var(--mute);display:flex;gap:10px;flex-wrap:wrap}
.hx-row .d{font-weight:600;font-size:14px}
.hx-row .d small{font-weight:400;color:var(--mute);font-size:12px;margin-inline-start:6px}
.hx-row .v{font-weight:700;font-size:15px;text-align:end}
.hx-row .s{grid-column:1/-1;font-size:11.5px;color:var(--mute);display:flex;gap:10px;flex-wrap:wrap}
.hx-seg .tb{margin-inline-start:auto}
.hx-sel{min-height:40px;border-radius:99px;border:1px solid var(--line);background:var(--surface,#fff);color:var(--mute);font-size:13px;padding:0 12px;flex:none;max-width:210px}
.hx-sel.on{background:var(--acc);border-color:var(--acc);color:var(--acc-ink,#fff)}
.hx-tw{overflow:auto;max-height:560px;border:1px solid var(--line);border-radius:14px}
.hx-tb{border-collapse:collapse;min-width:100%;font-size:12.5px;white-space:nowrap}
.hx-tb th{position:sticky;top:0;background:var(--surface2,var(--card,#f5f8fc));color:var(--mute);font-weight:600;padding:9px 10px;text-align:end;border-bottom:1px solid var(--line)}
.hx-tb th:first-child,.hx-tb td:first-child{text-align:start}
.hx-tb td{padding:7px 10px;text-align:end;border-bottom:1px dashed var(--line)}
.hx-tb td.nm{direction:ltr;text-align:start}
.hx-tb tr.sum td{font-weight:700;background:var(--surface2,var(--card,#f5f8fc));border-bottom:1px solid var(--line)}
.hx-up{color:var(--up,#087a4f)}.hx-dn{color:var(--down,#c8243f)}
.hx-runs{display:flex;flex-wrap:wrap;gap:4px 10px;font-size:11px;color:var(--mute);padding:4px 0}.hx-runs .rt,.hx-tb td.rn .rt{white-space:nowrap}.hx-tb td.rn{font-size:11px;color:var(--mute);min-width:180px}
.hx-note,.hx-empty{font-size:12px;color:var(--mute);text-align:center;padding:6px}
.hx-empty{padding:22px}
`;

// ساعتی: [اولین، کف، سقف، آخرین، جمع، تعداد] — روزانه: شیء با همان کلیدها (o, lo, hi, c, s, n)
const norm = v => Array.isArray(v) ? { o: v[0], lo: v[1], hi: v[2], c: v[3], s: v[4], n: v[5], pts: v[6] } : v;
const normAll = box => box && Object.fromEntries(Object.entries(box).map(([k, v]) => [k, norm(v)]));
const isWorld = m => m.startsWith('w|');
const info = (h, m) => { const x = METRICS.find(y => y[0] === m); return x ? { name: x[1], unit: x[2] } : { name: h?.meta?.[m]?.t || m, unit: h?.meta?.[m]?.u || '' }; };
function points(h, m, range) {
  if (range === 'h') return Object.keys(h.hours || {}).sort().filter(k => h.hours[k][m] != null).map(k => {
    const src = normAll(h.hours[k]._s?.[m]), rs = src ? Object.values(src) : [];
    return { k, v: h.hours[k][m], src, pts: h.hours[k]._p?.[m], lo: rs.length ? Math.min(...rs.map(r => r.lo)) : undefined, hi: rs.length ? Math.max(...rs.map(r => r.hi)) : undefined };
  });
  let ks = Object.keys(h.days || {}).sort().filter(k => h.days[k][m]);
  if (range !== 'all') ks = ks.slice(-Number(range));
  return ks.map(k => { const r = h.days[k][m]; return { k, v: r.s / r.n, lo: r.lo, hi: r.hi, o: r.o, c: r.c, n: r.n, src: normAll(h.days[k].src?.[m]) }; });
}

function chart(p, d) {
  const W = 320, H = 150, L = 6, R = 6, T = 14, B = 20;
  const lo = Math.min(...p.map(x => x.lo ?? x.v)), hi = Math.max(...p.map(x => x.hi ?? x.v)), rg = (hi - lo) || 1;
  const X = i => L + (p.length === 1 ? (W - L - R) / 2 : i * (W - L - R) / (p.length - 1));
  const Y = v => H - B - (v - lo) / rg * (H - T - B);
  const line = p.map((x, i) => (i ? 'L' : 'M') + X(i).toFixed(1) + ' ' + Y(x.v).toFixed(1)).join('');
  const band = p[0].lo == null ? '' : `<path d="${p.map((x, i) => (i ? 'L' : 'M') + X(i).toFixed(1) + ' ' + Y(x.hi).toFixed(1)).join('')}${[...p].reverse().map((x, i) => 'L' + X(p.length - 1 - i).toFixed(1) + ' ' + Y(x.lo).toFixed(1)).join('')}Z" fill="var(--acc)" opacity=".14"/>`;
  const dot = p.length === 1 ? `<circle cx="${X(0)}" cy="${Y(p[0].v)}" r="4" fill="var(--acc)"/>` : '';
  const t = (x, y, s, a) => `<text x="${x}" y="${y}" font-size="9.5" fill="var(--mute)" text-anchor="${a}">${s}</text>`;
  return `<svg class="hx-ch" viewBox="0 0 ${W} ${H}" role="img" aria-label="نمودار تاریخچه">
    <path d="M${L} ${T}H${W - R}M${L} ${(H - B + T) / 2}H${W - R}M${L} ${H - B}H${W - R}" stroke="var(--line)" stroke-width="1" stroke-dasharray="3 4"/>
    ${band}<path d="${line}" fill="none" stroke="var(--acc)" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>${dot}
    ${t(L, T - 3, fa(hi, d), 'start')}${t(L, H - B - 4, fa(lo, d), 'start')}
    ${t(L, H - 5, F_NUM.format(dateOf(p[0].k)), 'start')}${t(W - R, H - 5, F_NUM.format(dateOf(p[p.length - 1].k)), 'end')}</svg>`;
}

const clock = (k, mm) => `${fa(+k.slice(11))}:${fa(mm).padStart(2, '۰')}`;
const runs = (k, pts, d) => (pts || []).map(([mm, v]) => `<span class="rt">${clock(k, mm)} ← ${fa(v, d)}</span>`).join('');
function detail(x, d) {
  const names = Object.keys(x.src || {});
  if (!names.length) return x.pts ? `<div class="hx-det" hidden><div class="t">ساعت دقیق هر استعلام</div><div class="hx-runs">${runs(x.k, x.pts, d)}</div></div>` : '';
  const rows = names.map(nm => ({ ...x.src[nm], nm, a: x.src[nm].s / x.src[nm].n })).sort((a, b) => a.a - b.a);
  const lo = Math.min(...rows.map(r => r.lo)), hi = Math.max(...rows.map(r => r.hi));
  const gap = rows.length > 1 ? (rows[rows.length - 1].a / rows[0].a - 1) * 100 : null;
  return `<div class="hx-det" hidden><div class="t">${fa(rows.length)} منبع · کف مطلق ${fa(lo, d)} · سقف مطلق ${fa(hi, d)}${gap == null ? '' : ` · اختلاف میانگین منابع ${fa(gap, 2)}٪`}</div>
    ${rows.map(r => `<div class="hx-sr"><span class="nm">${r.nm}</span><b>${fa(r.a, d)}</b>
      <span class="s"><span>کف ${fa(r.lo, d)}</span><span>سقف ${fa(r.hi, d)}</span><span>اولین ${fa(r.o, d)}</span><span>آخرین ${fa(r.c, d)}</span><span>${fa(r.n)} نمونه</span></span>${r.pts ? `<div class="hx-runs">${runs(x.k, r.pts, d)}</div>` : ''}</div>`).join('')}${x.pts ? `<div class="t">میانگین در هر استعلام</div><div class="hx-runs">${runs(x.k, x.pts, d)}</div>` : ''}</div>`;
}
/* جدول بلند: برای هر روز (یا ساعت) یک ردیف «میانگین همه منابع» و زیرش یک ردیف برای هر منبع */
function table(p, range, d) {
  const hr = range === 'h', f = v => fa(v, d);
  const body = [...p].reverse().map(x => {
    const day = F_NUM.format(dateOf(x.k)) + (hr ? ` ${fa(+x.k.slice(11))}:۰۰` : '');
    const sum = `<tr class="sum"><td>${day}</td><td class="nm">میانگین همه منابع</td><td>${f(x.v)}</td><td>${f(x.lo ?? x.v)}</td><td>${f(x.hi ?? x.v)}</td><td>${f(x.o ?? x.v)}</td><td>${f(x.c ?? x.v)}</td><td>${x.n ? fa(x.n) : '—'}</td>${hr ? `<td class="rn">${runs(x.k, x.pts, d)}</td>` : ''}</tr>`;
    const rows = Object.entries(x.src || {}).sort((a, b) => a[1].s / a[1].n - b[1].s / b[1].n)
      .map(([nm, r]) => `<tr><td></td><td class="nm">${nm}</td><td>${f(r.s / r.n)}</td><td>${f(r.lo)}</td><td>${f(r.hi)}</td><td>${f(r.o)}</td><td>${f(r.c)}</td><td>${fa(r.n)}</td>${hr ? `<td class="rn">${runs(x.k, r.pts, d)}</td>` : ''}</tr>`).join('');
    return sum + rows;
  }).join('');
  return `<div class="hx-tw"><table class="hx-tb"><thead><tr><th>${hr ? 'ساعت' : 'تاریخ'}</th><th>منبع</th><th>میانگین</th><th>کف</th><th>سقف</th><th>اولین</th><th>آخرین</th><th>نمونه</th>${hr ? '<th>ساعت استعلام ← قیمت</th>' : ''}</tr></thead><tbody>${body}</tbody></table></div>`;
}
const tag = c => c == null ? '' : `<span class="${c >= 0 ? 'hx-up' : 'hx-dn'}" dir="ltr">${c >= 0 ? '▲' : '▼'} ${fa(Math.abs(c), 2)}٪</span>`;

function render(st) {
  const { el, h, m, r } = st, meta = [0, 0, info(h, m).unit], d = (m === 'brent' || isWorld(m)) ? 2 : 0;
  const chips = METRICS.map(x => `<button data-m="${x[0]}" aria-pressed="${x[0] === m}">${x[1]}</button>`).join('');
  const wm = Object.keys(h?.meta || {}).filter(isWorld), groups = [...new Set(wm.map(k => h.meta[k].g))];
  const wsel = wm.length ? `<select class="hx-sel${isWorld(m) ? ' on' : ''}" data-w aria-label="قیمت جهانی ادویه"><option value="">بازار جهانی ادویه…</option>${groups.map(g => `<optgroup label="${g}">${wm.filter(k => h.meta[k].g === g).map(k => `<option value="${k}" ${k === m ? 'selected' : ''}>${h.meta[k].t}</option>`).join('')}</optgroup>`).join('')}</select>` : '';
  const seg = RANGES.map(x => `<button data-r="${x[0]}" aria-pressed="${x[0] === r}">${x[1]}</button>`).join('') + `<button class="tb" data-t aria-pressed="${!!st.t}">${st.t ? '✓ ' : ''}جزئیات بیشتر (جدول)</button>`;
  let body;
  if (!h) body = `<div class="hx-empty">${st.failed ? 'دریافت تاریخچه ممکن نشد. اینترنت را بررسی کنید.' : 'در حال دریافت تاریخچه…'}</div>`;
  else {
    const p = points(h, m, r);
    if (!p.length) body = '<div class="hx-empty">برای این مورد هنوز داده‌ای ثبت نشده است. تاریخچه با هر به‌روزرسانی قیمت کامل‌تر می‌شود.</div>';
    else {
      const w = p.reduce((a, x) => a + (x.n || 1), 0), avg = p.reduce((a, x) => a + x.v * (x.n || 1), 0) / w;
      const lo = Math.min(...p.map(x => x.lo ?? x.v)), hi = Math.max(...p.map(x => x.hi ?? x.v));
      const ch = (p[p.length - 1].c ?? p[p.length - 1].v) / (p[0].o ?? p[0].v) * 100 - 100;
      const stats = [['میانگین', fa(avg, d)], ['تغییر در بازه', tag(p.length > 1 ? ch : null) || '—'], ['کمترین', fa(lo, d)], ['بیشترین', fa(hi, d)]]
        .map(([k, v]) => `<div><small>${k}</small><b>${v}</b></div>`).join('');
      const max = window.BZB_APP ? st.max : Infinity;  // اپ: اول ۳۰ ردیف
      const rows = [...p].reverse().slice(0, max + 1).map((x, i, a) => {
        if (i === max) return '';
        const prev = a[i + 1], cur = x.c ?? x.v, c = prev ? (cur / (prev.c ?? prev.v) - 1) * 100 : null;
        const day = F_NUM.format(dateOf(x.k)), wd = F_LONG.format(dateOf(x.k)).split(' ')[0];
        const det = detail(x, d), btn = det ? ' has' : '', exp = det ? 'aria-expanded="false"' : '', more = det ? '<i>منابع ▾</i>' : '';
        if (r === 'h') return `<button class="hx-row${btn}" ${exp}><span class="d">${day}<small>${wd} · ساعت ${fa(+x.k.slice(11))}:۰۰ تا ${fa(+x.k.slice(11) + 1)}:۰۰</small>${more}</span><span class="v">${fa(x.v, d)}</span><span class="s">${x.lo != null ? `<span>کف ${fa(x.lo, d)}</span><span>سقف ${fa(x.hi, d)}</span>` : ''}${tag(c)}</span></button>${det}`;
        return `<button class="hx-row${btn}" ${exp}><span class="d">${day}<small>${wd}</small>${more}</span><span class="v">${fa(x.v, d)}</span>
          <span class="s"><span>کف ${fa(x.lo, d)}</span><span>سقف ${fa(x.hi, d)}</span><span>پایانی ${fa(x.c, d)}</span><span>${fa(x.n)} نمونه</span>${tag(c)}</span></button>${det}`;
      }).join('');
      const more = p.length > max ? `<div class="hx-seg"><button data-more>ردیف‌های بیشتر</button></div>` : '';
      const list = st.t ? table(p.slice(-max), r, d) + more : `<div class="hx-list">${rows}</div>${more}`;
      const first = Object.keys(h.days || {}).sort()[0];
      body = `<div class="hx-st">${stats}</div>${p.length > 1 ? chart(p, d) : ''}${list}
        <div class="hx-note">واحد: ${meta[2]} · تقویم شمسی و ساعت تهران · ${r === 'h' ? 'آخرین قیمت هر ساعت (جزئیات منابع ۳ روز اخیر)' : 'قیمت هر روز = میانگین همه‌ی نمونه‌های آن روز؛ روی هر روز بزنید تا کف و سقف هر منبع را ببینید'}${first ? ` · آرشیو از ${F_NUM.format(dateOf(first))}` : ''}</div>`;
    }
  }
  el.innerHTML = `<div class="hx-chips" role="group" aria-label="نوع قیمت">${chips}${wsel}</div><div class="hx-seg" role="group" aria-label="بازه">${seg}</div>${body}`;
}

async function load(st) {
  try {
    let h;
    if (window.bzbGet) h = await window.bzbGet('data/price_history.json');  // اپ: دو مسیر، مهلت ۸ ثانیه، ETag
    else { const res = await fetch(`${SRC}?_=${Math.floor(Date.now() / 60000)}`, { cache: 'no-store' }); if (!res.ok) throw 0; h = await res.json(); }
    const text = JSON.stringify(h);
    st.failed = false;
    if (text === JSON.stringify(st.h)) return;  // چیزی عوض نشده: ردیف‌های باز بسته نشوند
    st.h = h;
    try { localStorage.setItem('hx_cache', text); } catch {}
  } catch { st.failed = true; if (st.h) return; }
  render(st);
}

function mount(el) {
  if (!document.getElementById('hx-css')) { const s = document.createElement('style'); s.id = 'hx-css'; s.textContent = css; document.head.append(s); }
  el.classList.add('hx');
  const st = { el, h: lsGet(), m: 'usd', r: '30', failed: false, max: 30, reload: () => load(st) };
  el.addEventListener('click', e => {
    const row = e.target.closest('.hx-row.has');
    if (row) { const det = row.nextElementSibling, open = det.hidden; det.hidden = !open; row.setAttribute('aria-expanded', open); row.querySelector('i').textContent = open ? 'منابع ▴' : 'منابع ▾'; return; }
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.m) st.m = b.dataset.m; else if (b.dataset.r) st.r = b.dataset.r; else if ('t' in b.dataset) st.t = !st.t; else if ('more' in b.dataset) st.max += 30; else return;
    if (!('more' in b.dataset)) st.max = 30;
    render(st);
  });
  el.addEventListener('change', e => { if ('w' in e.target.dataset && e.target.value) { st.m = e.target.value; render(st); } });
  render(st); load(st);
  return st;
}
window.Hx = { mount };
})();
