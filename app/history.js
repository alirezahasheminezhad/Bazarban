/* تاریخچه‌ی قیمت به تقویم شمسی — یک منبع برای سایت و اپ اندروید.
   استفاده: Hx.mount(element)  ·  داده: price_history.json از شاخه‌ی data (روزانه: باز/بسته/کم/زیاد/میانگین + ساعتی ۷ روز اخیر) */
(() => {
const SRC = 'https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/data/price_history.json';
const METRICS = [
  ['rate', 'دلار نهایی', 'تومان'], ['usd', 'دلار', 'تومان'], ['usdt', 'تتر', 'تومان'], ['gold', 'طلا', 'تومان'],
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
.hx-up{color:var(--up,#087a4f)}.hx-dn{color:var(--down,#c8243f)}
.hx-note,.hx-empty{font-size:12px;color:var(--mute);text-align:center;padding:6px}
.hx-empty{padding:22px}
`;

function points(h, m, range) {
  if (range === 'h') return Object.keys(h.hours || {}).sort().filter(k => h.hours[k][m] != null).map(k => ({ k, v: h.hours[k][m] }));
  let ks = Object.keys(h.days || {}).sort().filter(k => h.days[k][m]);
  if (range !== 'all') ks = ks.slice(-Number(range));
  return ks.map(k => { const r = h.days[k][m]; return { k, v: r.s / r.n, lo: r.lo, hi: r.hi, o: r.o, c: r.c, n: r.n, src: h.days[k].src?.[m] }; });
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

function detail(x, d) {
  const names = Object.keys(x.src || {}); if (!names.length) return '';
  const rows = names.map(nm => ({ ...x.src[nm], nm, a: x.src[nm].s / x.src[nm].n })).sort((a, b) => a.a - b.a);
  const lo = Math.min(...rows.map(r => r.lo)), hi = Math.max(...rows.map(r => r.hi));
  const gap = rows.length > 1 ? (rows[rows.length - 1].a / rows[0].a - 1) * 100 : null;
  return `<div class="hx-det" hidden><div class="t">${fa(rows.length)} منبع · کف مطلق ${fa(lo, d)} · سقف مطلق ${fa(hi, d)}${gap == null ? '' : ` · اختلاف میانگین منابع ${fa(gap, 2)}٪`}</div>
    ${rows.map(r => `<div class="hx-sr"><span class="nm">${r.nm}</span><b>${fa(r.a, d)}</b>
      <span class="s"><span>کف ${fa(r.lo, d)}</span><span>سقف ${fa(r.hi, d)}</span><span>اولین ${fa(r.o, d)}</span><span>آخرین ${fa(r.c, d)}</span><span>${fa(r.n)} نمونه</span></span></div>`).join('')}</div>`;
}
const tag = c => c == null ? '' : `<span class="${c >= 0 ? 'hx-up' : 'hx-dn'}" dir="ltr">${c >= 0 ? '▲' : '▼'} ${fa(Math.abs(c), 2)}٪</span>`;

function render(st) {
  const { el, h, m, r } = st, meta = METRICS.find(x => x[0] === m), d = m === 'brent' ? 2 : 0;
  const chips = METRICS.map(x => `<button data-m="${x[0]}" aria-pressed="${x[0] === m}">${x[1]}</button>`).join('');
  const seg = RANGES.map(x => `<button data-r="${x[0]}" aria-pressed="${x[0] === r}">${x[1]}</button>`).join('');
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
      const rows = [...p].reverse().map((x, i, a) => {
        const prev = a[i + 1], cur = x.c ?? x.v, c = prev ? (cur / (prev.c ?? prev.v) - 1) * 100 : null;
        const day = F_NUM.format(dateOf(x.k)), wd = F_LONG.format(dateOf(x.k)).split(' ')[0];
        if (r === 'h') return `<div class="hx-row"><span class="d">${day}<small>${wd} · ساعت ${fa(+x.k.slice(11))}:۰۰</small></span><span class="v">${fa(x.v, d)}</span><span class="s">${tag(c)}</span></div>`;
        const det = detail(x, d);
        return `<button class="hx-row${det ? ' has' : ''}" ${det ? 'aria-expanded="false"' : ''}><span class="d">${day}<small>${wd}</small>${det ? '<i>منابع ▾</i>' : ''}</span><span class="v">${fa(x.v, d)}</span>
          <span class="s"><span>کف ${fa(x.lo, d)}</span><span>سقف ${fa(x.hi, d)}</span><span>پایانی ${fa(x.c, d)}</span><span>${fa(x.n)} نمونه</span>${tag(c)}</span></button>${det}`;
      }).join('');
      const first = Object.keys(h.days || {}).sort()[0];
      body = `<div class="hx-st">${stats}</div>${p.length > 1 ? chart(p, d) : ''}<div class="hx-list">${rows}</div>
        <div class="hx-note">واحد: ${meta[2]} · تقویم شمسی و ساعت تهران · ${r === 'h' ? 'آخرین قیمت هر ساعت' : 'قیمت هر روز = میانگین همه‌ی نمونه‌های آن روز؛ روی هر روز بزنید تا کف و سقف هر منبع را ببینید'}${first ? ` · آرشیو از ${F_NUM.format(dateOf(first))}` : ''}</div>`;
    }
  }
  el.innerHTML = `<div class="hx-chips" role="group" aria-label="نوع قیمت">${chips}</div><div class="hx-seg" role="group" aria-label="بازه">${seg}</div>${body}`;
}

async function load(st) {
  try {
    const res = await fetch(`${SRC}?_=${Math.floor(Date.now() / 60000)}`, { cache: 'no-store' });
    if (!res.ok) throw 0;
    st.h = await res.json(); st.failed = false;
    try { localStorage.setItem('hx_cache', JSON.stringify(st.h)); } catch {}
  } catch { st.failed = true; }
  render(st);
}

function mount(el) {
  if (!document.getElementById('hx-css')) { const s = document.createElement('style'); s.id = 'hx-css'; s.textContent = css; document.head.append(s); }
  el.classList.add('hx');
  const st = { el, h: lsGet(), m: 'usd', r: '30', failed: false };
  el.addEventListener('click', e => {
    const row = e.target.closest('.hx-row.has');
    if (row) { const det = row.nextElementSibling, open = det.hidden; det.hidden = !open; row.setAttribute('aria-expanded', open); row.querySelector('i').textContent = open ? 'منابع ▴' : 'منابع ▾'; return; }
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.m) st.m = b.dataset.m; else if (b.dataset.r) st.r = b.dataset.r; else return;
    render(st);
  });
  render(st); load(st);
  return st;
}
window.Hx = { mount };
})();
