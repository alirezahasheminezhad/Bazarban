/* تاریخچه‌ی کامل (منابع، نرخ نهایی، زردچوبه/فلفل، لحظه‌ای، سلامت منابع، جهانی + خروجی اکسل کامل)
   یک منبع برای سایت و اپ اندروید. استفاده: Hxf.mount(element)
   بک‌اند: Cloudflare Worker بازاربان-هیستوری (فقط همین، بدون تنظیم آدرس). ورود با توکن، مثل رمز مدیر در index.html. */
(() => {
const API = 'https://bazarban-history.ezaccess14ea188.workers.dev';
const TOK_KEY = 'bazarban_hist_token';
const PAGE = window.BZB_APP ? 30 : 100;
/* اپ: آخرین پاسخ هر درخواست نگه داشته می‌شود تا صفحه فوراً دیده شود و پشت صحنه تازه شود */
const CKEY = 'bzb_hxf_cache';
let cache = {}; try { cache = JSON.parse(localStorage.getItem(CKEY)) || {}; } catch {}
function remember(k, text) {
  if (text.length > 150000) return;
  delete cache[k]; cache[k] = text;
  Object.keys(cache).slice(0, -30).forEach(x => delete cache[x]);
  try { localStorage.setItem(CKEY, JSON.stringify(cache)); } catch { cache = {}; }
}

const css = `
.hxf{display:grid;gap:14px;font-family:inherit;color:var(--ink)}
.hxf *{box-sizing:border-box}
.hxf button,.hxf input,.hxf select{font:inherit;color:inherit}
.hxf button{cursor:pointer}
.hxf-top{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.hxf-nav{display:flex;gap:4px;background:var(--surface2,var(--card,#f5f8fc));border:1px solid var(--line);border-radius:14px;padding:4px;overflow:auto;max-width:100%}
.hxf-nav button{border:0;background:0;border-radius:10px;min-height:38px;padding:0 13px;color:var(--mute);white-space:nowrap;font-size:13px}
.hxf-nav button.on{background:var(--acc);color:var(--acc-ink,#fff);font-weight:700}
.hxf-sp{flex:1}
.hxf-pill{display:inline-flex;align-items:center;gap:7px;font-size:12.5px;padding:3px 12px;border-radius:99px;background:color-mix(in srgb,var(--c,var(--mute)) 14%,transparent);color:var(--c,var(--mute));white-space:nowrap}
.hxf-dot{width:7px;height:7px;border-radius:50%;background:currentColor}
.hxf-sub{color:var(--mute);font-size:13px;overflow-wrap:anywhere;min-width:0}
.hxf-msg{padding:12px 16px;border-radius:14px;border:1px solid var(--down,#c8243f);color:var(--down,#c8243f);background:color-mix(in srgb,var(--down,#c8243f) 8%,transparent);font-size:13px}
.hxf-panel{background:var(--surface,#fff);border:1px solid var(--line);border-radius:18px;padding:16px;display:grid;gap:12px}
.hxf-panel h2{font-size:15px;font-weight:700;display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.hxf-row{display:flex;gap:9px;flex-wrap:wrap;align-items:center}
.hxf-row+.hxf-row{margin-top:2px}
.hxf-btn{display:inline-flex;align-items:center;justify-content:center;gap:7px;min-height:38px;padding:0 14px;border:1px solid var(--line);background:var(--surface2,var(--card,#f5f8fc));border-radius:11px;font-size:13px;white-space:nowrap}
.hxf-btn.p{background:var(--acc);color:var(--acc-ink,#fff);border-color:transparent;font-weight:700}
.hxf-btn.sm{min-height:33px;padding:0 11px;font-size:12.5px;border-radius:9px}
.hxf-btn:disabled{opacity:.5;pointer-events:none}
.hxf-seg{display:inline-flex;background:var(--surface2,var(--card,#f5f8fc));border-radius:11px;padding:3px;gap:2px;overflow:auto;max-width:100%}
.hxf-seg button{border:0;background:0;border-radius:8px;min-height:32px;padding:0 12px;color:var(--mute);font-size:12.5px}
.hxf-seg button.on{background:var(--surface,#fff);color:var(--ink);font-weight:700}
.hxf-chips{display:flex;gap:7px;flex-wrap:wrap}
.hxf-chip{border:1px solid var(--line);background:var(--surface2,var(--card,#f5f8fc));border-radius:99px;padding:0 13px;min-height:33px;color:var(--mute);font-size:12.5px}
.hxf-chip.on{border-color:var(--acc);color:var(--acc);background:color-mix(in srgb,var(--acc) 10%,var(--surface2,#f5f8fc));font-weight:600}
.hxf-lbl{color:var(--mute);font-size:12.5px}
.hxf-jp{display:inline-flex;gap:4px;align-items:center;direction:rtl}
.hxf-jp select{min-height:32px;padding:0 5px;border-radius:9px;border:1px solid var(--line);background:var(--surface,#fff)}
.hxf input,.hxf-jp select,.hxf select{background:var(--surface,#fff);border:1px solid var(--line);border-radius:10px;min-height:36px;padding:0 10px}
.hxf-stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:10px}
.hxf-stat{background:var(--surface2,var(--card,#f5f8fc));border-radius:14px;padding:11px 13px}
.hxf-stat small{color:var(--mute);display:block;font-size:11.5px}
.hxf-stat b{font-size:17px;font-weight:800;display:block}
.hxf-stat em{font-style:normal;font-size:11.5px;color:var(--mute)}
.hxf-up{color:var(--up,#087a4f)}.hxf-dn{color:var(--down,#c8243f)}
.hxf-chartbox{position:relative;direction:ltr;min-height:220px}
.hxf-chartbox svg{width:100%;height:auto;display:block;overflow:visible}
.hxf-tip{position:absolute;pointer-events:none;background:var(--surface2,var(--card,#f5f8fc));border:1px solid var(--line);border-radius:11px;padding:7px 11px;font-size:12.5px;direction:rtl;min-width:160px;z-index:5}
.hxf-tbl{overflow:auto;max-height:65vh;border:1px solid var(--line);border-radius:14px}
.hxf-tbl table{border-collapse:separate;border-spacing:0;width:100%;font-size:13px}
.hxf-tbl th{position:sticky;top:0;background:var(--surface2,var(--card,#f5f8fc));z-index:2;text-align:center;padding:9px 11px;font-weight:600;white-space:nowrap;border-bottom:1px solid var(--line)}
.hxf-tbl td{padding:8px 11px;text-align:center;white-space:nowrap;border-bottom:1px dashed var(--line)}
.hxf-tbl td.t,.hxf-tbl th.t{text-align:start;position:sticky;inset-inline-start:0;background:var(--surface,#fff);z-index:1}
.hxf-tbl th.t{background:var(--surface2,var(--card,#f5f8fc));z-index:3}
.hxf-lo{color:var(--up,#087a4f);font-weight:700}.hxf-hi{color:var(--down,#c8243f);font-weight:700}.hxf-na{color:var(--mute);opacity:.6}
.hxf-num{direction:ltr;unicode-bidi:embed;font-variant-numeric:tabular-nums}
.hxf-ltr{direction:ltr;unicode-bidi:embed}
.hxf-pg{display:flex;gap:9px;align-items:center;justify-content:center;margin-top:4px;color:var(--mute);font-size:12.5px}
.hxf-cards{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:11px}
.hxf-card{background:var(--surface2,var(--card,#f5f8fc));border:1px solid var(--line);border-radius:16px;padding:14px}
.hxf-card h3{font-size:13.5px;display:flex;justify-content:space-between;align-items:baseline;gap:7px}
.hxf-card .big{font-size:20px;font-weight:800;margin:4px 0 8px}
.hxf-card table{font-size:12px}
.hxf-bar{height:6px;border-radius:8px;background:var(--line);overflow:hidden;min-width:60px}
.hxf-bar i{display:block;height:100%;background:var(--acc)}
.hxf-empty{color:var(--mute);text-align:center;padding:30px 10px;font-size:13px}
.hxf-spinner{width:18px;height:18px;border:3px solid var(--line);border-top-color:var(--acc);border-radius:50%;animation:hxf-sp .8s linear infinite;display:inline-block}
@keyframes hxf-sp{to{rotate:360deg}}
.hxf-toast{position:absolute;bottom:8px;left:50%;translate:-50% 0;background:var(--surface2,var(--card,#f5f8fc));border:1px solid var(--line);padding:8px 16px;border-radius:12px;font-size:12.5px;z-index:9}
.hxf-toast.e{border-color:var(--down,#c8243f);color:var(--down,#c8243f)}
@media(max-width:700px){.hxf-panel{padding:12px}.hxf-tbl{max-height:52vh}}
@media(max-width:560px){
.hxf{gap:10px}
.hxf-panel{padding:11px;border-radius:14px;gap:10px}
.hxf-top{flex-direction:column;align-items:stretch;gap:8px}
.hxf-top>.hxf-sp{display:none}
.hxf-row{flex-direction:column;align-items:stretch;gap:8px}
.hxf-row+.hxf-row{margin-top:0}
.hxf-row>.hxf-sp{display:none}
.hxf-btn,.hxf-chip{min-height:44px}
.hxf-seg button,.hxf-nav button{min-height:40px}
.hxf input,.hxf select,.hxf-jp select{min-height:42px}
.hxf-jp{flex-wrap:wrap}
.hxf-stats{grid-template-columns:repeat(2,1fr);gap:8px}
.hxf-cards{grid-template-columns:1fr}
.hxf-nav{flex-wrap:wrap;overflow:visible;max-width:none}
.hxf-seg{flex-wrap:wrap;overflow:visible;max-width:none;width:100%}
.hxf-seg button{flex:1 1 auto}
/* جدول‌های پرستون روی موبایل اسکرول افقی نمی‌خورن؛ هر ردیف یک کارت می‌شه */
.hxf-tbl{max-height:none;border:0;overflow:visible}
.hxf-tbl table,.hxf-tbl tbody,.hxf-tbl tr{display:block;width:100%}
.hxf-tbl thead{display:none}
.hxf-tbl tr{background:var(--surface,#fff);border:1px solid var(--line);border-radius:14px;padding:10px 12px;margin-bottom:8px}
.hxf-tbl td{display:flex;justify-content:space-between;align-items:center;gap:10px;padding:7px 2px;white-space:normal;text-align:end;border-bottom:1px dashed var(--line);position:static}
.hxf-tbl td:last-child{border-bottom:0}
.hxf-tbl td:before{content:attr(data-label);color:var(--mute);font-size:11.5px;text-align:start}
.hxf-tbl td.t{display:block;text-align:start;border-bottom:1px solid var(--line);margin-bottom:4px;padding-bottom:8px;background:transparent}
.hxf-tbl td.t:before{content:none}
}
`;

/* ---------- هلپرها ---------- */
const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const fa = s => String(s).replace(/\d/g, d => '۰۱۲۳۴۵۶۷۸۹'[d]).replace(/,/g, '٬');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const NAMES = { btc_toman: 'بیت‌کوین (تومان)', btc_usd: 'بیت‌کوین (دلار)' };
const ORDER = ['usd', 'usdt', 'aed', 'gold', 'coin', 'afn', 'pkr', 'brent', 'btc_toman', 'btc_usd'];
const uni = id => id === 'brent' || id === 'btc_usd' ? 'دلار' : 'تومان';
const fmt = (v, id) => { if (v == null || !Number.isFinite(v)) return '—'; const a = Math.abs(v), mn = id === 'brent' ? 2 : 0, d = Math.max(mn, a >= 1000 ? 0 : a >= 100 ? 1 : a >= 1 ? 2 : 4); return fa(v.toLocaleString('en-US', { maximumFractionDigits: d, minimumFractionDigits: mn })); };

/* ---------- زمان: میلادی <-> شمسی (تهران، UTC+3:30 ثابت) ---------- */
const TEH = 210 * 6e4;
const fJ = new Intl.DateTimeFormat('fa-IR-u-ca-persian-nu-latn', { timeZone: 'UTC', year: 'numeric', month: '2-digit', day: '2-digit' });
const fT = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Tehran', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' });
const fW = new Intl.DateTimeFormat('fa-IR', { timeZone: 'Asia/Tehran', weekday: 'long' });
const MON = ['فروردین', 'اردیبهشت', 'خرداد', 'تیر', 'مرداد', 'شهریور', 'مهر', 'آبان', 'آذر', 'دی', 'بهمن', 'اسفند'];
const jp = ms => { const p = Object.fromEntries(fJ.formatToParts(ms).map(x => [x.type, x.value])); return { y: +p.year, m: +p.month, d: +p.day }; };
const tehMs = ts => new Date(ts).getTime() + TEH;
const jDate = ts => { const p = jp(tehMs(ts)); return `${p.y}/${String(p.m).padStart(2, '0')}/${String(p.d).padStart(2, '0')}`; };
const jTime = ts => fT.format(new Date(ts));
const jWeek = ts => fW.format(new Date(ts));
const jFull = ts => fa(jDate(ts) + '  ' + jTime(ts));
function jToMs(y, m, d, hh = 0, mm = 0) {
  let t = Date.UTC(y + 621, 2, 21) + Math.round((m - 1) * 30.4 + d - 1) * 864e5;
  for (let i = 0; i < 40; i++) { const p = jp(t), diff = (y - p.y) * 372 + (m - p.m) * 31 + (d - p.d); if (!diff) break; t += (diff > 0 ? 1 : -1) * 864e5; }
  t = Math.floor(t / 864e5) * 864e5; return t + (hh * 60 + mm) * 6e4 - TEH;
}
const isoMs = ms => new Date(ms).toISOString().replace(/\.\d+Z$/, 'Z');
function picker(id, ms) {
  const p = jp(ms + TEH), t = new Date(ms + TEH), y0 = p.y;
  return `<span class="hxf-jp" id="${id}"><select data-k="y">${[y0 - 1, y0, y0 + 1].map(y => `<option value="${y}" ${y === p.y ? 'selected' : ''}>${fa(y)}</option>`).join('')}</select><select data-k="m">${MON.map((n, i) => `<option value="${i + 1}" ${i + 1 === p.m ? 'selected' : ''}>${n}</option>`).join('')}</select><select data-k="d">${Array.from({ length: 31 }, (_, i) => `<option value="${i + 1}" ${i + 1 === p.d ? 'selected' : ''}>${fa(i + 1)}</option>`).join('')}</select><span class="hxf-lbl">ساعت</span><select data-k="h">${Array.from({ length: 24 }, (_, i) => `<option value="${i}" ${i === t.getUTCHours() ? 'selected' : ''}>${fa(String(i).padStart(2, '0'))}</option>`).join('')}</select>:<select data-k="n">${Array.from({ length: 60 }, (_, i) => `<option value="${i}" ${i === t.getUTCMinutes() ? 'selected' : ''}>${fa(String(i).padStart(2, '0'))}</option>`).join('')}</select></span>`;
}

/* ---------- xlsx/csv (بدون وابستگی بیرونی، همان‌طور که در فایل اصلی بود) ---------- */
const enc = new TextEncoder();
const crcT = (() => { const t = []; for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; } return t; })();
const crc = b => { let c = -1; for (let i = 0; i < b.length; i++) c = crcT[(c ^ b[i]) & 255] ^ (c >>> 8); return (c ^ -1) >>> 0; };
function zip(files) {
  const parts = [], cd = []; let off = 0;
  for (const f of files) {
    const nb = enc.encode(f.name), c = crc(f.data), n = f.data.length;
    const h = new DataView(new ArrayBuffer(30)); h.setUint32(0, 0x04034b50, true); h.setUint16(4, 20, true); h.setUint16(6, 0x0800, true); h.setUint16(12, 0x21, true); h.setUint32(14, c, true); h.setUint32(18, n, true); h.setUint32(22, n, true); h.setUint16(26, nb.length, true);
    parts.push(new Uint8Array(h.buffer), nb, f.data);
    const d = new DataView(new ArrayBuffer(46)); d.setUint32(0, 0x02014b50, true); d.setUint16(4, 20, true); d.setUint16(6, 20, true); d.setUint16(8, 0x0800, true); d.setUint16(14, 0x21, true); d.setUint32(16, c, true); d.setUint32(20, n, true); d.setUint32(24, n, true); d.setUint16(28, nb.length, true); d.setUint32(42, off, true);
    cd.push(new Uint8Array(d.buffer), nb); off += 30 + nb.length + n;
  }
  const sz = cd.reduce((s, x) => s + x.length, 0), e = new DataView(new ArrayBuffer(22)); e.setUint32(0, 0x06054b50, true); e.setUint16(8, files.length, true); e.setUint16(10, files.length, true); e.setUint32(12, sz, true); e.setUint32(16, off, true);
  return new Blob([...parts, ...cd, new Uint8Array(e.buffer)], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' });
}
const xe = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c])).replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, '');
const colL = n => { let s = ''; n++; while (n) { const m = (n - 1) % 26; s = String.fromCharCode(65 + m) + s; n = ((n - 1) / 26) | 0; } return s; };
function sheetXml(sh) {
  const C = sh.cols; let x = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView rightToLeft="1" workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><sheetFormatPr defaultRowHeight="18"/>';
  x += '<cols>' + C.map((c, i) => `<col min="${i + 1}" max="${i + 1}" width="${c.w || 14}" customWidth="1"/>`).join('') + '</cols><sheetData><row r="1">' + C.map((c, i) => `<c r="${colL(i)}1" s="1" t="inlineStr"><is><t>${xe(c.h)}</t></is></c>`).join('') + '</row>';
  sh.rows.forEach((r, ri) => { x += `<row r="${ri + 2}">`; r.forEach((v, i) => { if (v === null || v === undefined || v === '') return; const ref = colL(i) + (ri + 2); x += typeof v === 'number' && Number.isFinite(v) ? `<c r="${ref}" s="${C[i].f || 0}"><v>${v}</v></c>` : `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${xe(v)}</t></is></c>`; }); x += '</row>'; });
  return x + `</sheetData><autoFilter ref="A1:${colL(C.length - 1)}${Math.max(1, sh.rows.length + 1)}"/></worksheet>`;
}
function xlsx(sheets) {
  const used = new Set(), names = sheets.map(s => { let n = s.name.replace(/[\[\]:*?\/\\]/g, ' ').slice(0, 31) || 'Sheet'; let k = n, i = 2; while (used.has(k)) k = n.slice(0, 28) + ' ' + i++; used.add(k); return k; });
  const H = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>', N = 'http://schemas.openxmlformats.org/';
  const files = [{ name: '[Content_Types].xml', x: H + `<Types xmlns="${N}package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>${sheets.map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join('')}</Types>` },
  { name: '_rels/.rels', x: H + `<Relationships xmlns="${N}package/2006/relationships"><Relationship Id="rId1" Type="${N}officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>` },
  { name: 'xl/workbook.xml', x: H + `<workbook xmlns="${N}spreadsheetml/2006/main" xmlns:r="${N}officeDocument/2006/relationships"><sheets>${names.map((n, i) => `<sheet name="${xe(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join('')}</sheets></workbook>` },
  { name: 'xl/_rels/workbook.xml.rels', x: H + `<Relationships xmlns="${N}package/2006/relationships">${sheets.map((_, i) => `<Relationship Id="rId${i + 1}" Type="${N}officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join('')}<Relationship Id="rId${sheets.length + 1}" Type="${N}officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>` },
  { name: 'xl/styles.xml', x: H + `<styleSheet xmlns="${N}spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Tahoma"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Tahoma"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF0B6B4F"/></patternFill></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="5"><xf/><xf fontId="1" fillId="2" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf><xf numFmtId="3" applyNumberFormat="1"/><xf numFmtId="4" applyNumberFormat="1"/><xf numFmtId="10" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>` },
  ...sheets.map((s, i) => ({ name: `xl/worksheets/sheet${i + 1}.xml`, x: sheetXml(s) }))].map(f => ({ name: f.name, data: enc.encode(f.x) }));
  return zip(files);
}
function download(blob, name) {
  if (window.BZB?.saveFile) {  // داخل APK لینک دانلود کار نمی‌کند؛ اندروید خودش ذخیره می‌کند
    const f = new FileReader(); f.onload = () => window.BZB.saveFile(name, blob.type.split(';')[0], f.result.split(',')[1]); f.readAsDataURL(blob); return;
  }
  const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = name; document.body.append(a); a.click(); setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 2000); }
const csv = sh => new Blob(['﻿' + [sh.cols.map(c => c.h)].concat(sh.rows).map(r => r.map(v => `"${String(v ?? '').replace(/"/g, '""')}"`).join(',')).join('\r\n')], { type: 'text/csv' });
const stamp = () => { const n = Date.now(); return jDate(n).replace(/\//g, '-') + '_' + jTime(n).replace(/:/g, ''); };
const XI = 2, XD = 3, XP = 4;
const tcols = [{ h: 'تاریخ شمسی', w: 13 }, { h: 'ساعت (تهران)', w: 12 }, { h: 'زمان UTC', w: 21 }];
const trow = ts => [jDate(ts), jTime(ts), ts];

/* ---------- نمودار (SVG دستی، بدون کتابخانه) ---------- */
function chart(host, series, id) {
  series = series.map(s => ({ ...s, pts: s.pts.map(p => ({ ...p, t: typeof p.t === 'number' ? p.t : Date.parse(p.t) })).filter(p => Number.isFinite(p.t)) }));
  const W = host.clientWidth || 600, H = 230, m = { l: 70, r: 14, t: 12, b: 30 }, pw = W - m.l - m.r, ph = H - m.t - m.b;
  const all = series.flatMap(s => s.pts); if (!all.length) { host.innerHTML = '<div class="hxf-empty">داده‌ای در این بازه نیست</div>'; return; }
  const xs = all.map(p => p.t), x0 = Math.min(...xs), x1 = Math.max(...xs) || x0 + 1, vs = all.flatMap(p => [p.v, p.lo, p.hi]).filter(v => v != null && Number.isFinite(v));
  let y0 = Math.min(...vs), y1 = Math.max(...vs); if (y0 === y1) { y0 *= .995; y1 *= 1.005; } const pad = (y1 - y0) * .08; y0 -= pad; y1 += pad;
  const X = t => m.l + (x1 === x0 ? pw / 2 : (t - x0) / (x1 - x0) * pw), Y = v => m.t + (1 - (v - y0) / (y1 - y0)) * ph;
  const span = (x1 - x0) / 864e5, xl = t => span <= 2 ? fa(jDate(t).slice(5) + ' ' + jTime(t).slice(0, 5)) : fa(jDate(t));
  let g = ''; for (let i = 0; i <= 4; i++) { const v = y0 + (y1 - y0) * i / 4, y = Y(v); g += `<line x1="${m.l}" x2="${W - m.r}" y1="${y}" y2="${y}" stroke="var(--line)" stroke-dasharray="3 4"/><text x="${m.l - 8}" y="${y + 4}" text-anchor="end" font-size="10.5" fill="var(--mute)">${fmt(v, id)}</text>`; }
  for (let i = 0; i <= 5; i++) { const t = x0 + (x1 - x0) * i / 5; g += `<text x="${X(t)}" y="${H - 8}" text-anchor="middle" font-size="10.5" fill="var(--mute)">${xl(t)}</text>`; }
  const path = (pts, k = 'v') => { let d = '', pen = false; for (const p of pts) { const v = p[k]; if (v == null || !Number.isFinite(v)) { pen = false; continue; } d += (pen ? 'L' : 'M') + X(p.t).toFixed(1) + ' ' + Y(v).toFixed(1); pen = true; } return d; };
  let body = ''; series.forEach((s, i) => {
    const b = s.pts.filter(p => p.lo != null && p.hi != null && p.lo !== p.hi);
    if (i === 0 && b.length > 2) body += `<path d="${path(b, 'hi')}${[...b].reverse().map(p => 'L' + X(p.t).toFixed(1) + ' ' + Y(p.lo).toFixed(1)).join('')}Z" fill="${s.color}" opacity=".13"/>`;
    body += `<path d="${path(s.pts)}" fill="none" stroke="${s.color}" stroke-width="${i === 0 ? 2.2 : 1.5}" stroke-linejoin="round"/>`;
    if (s.pts.length <= 60) body += s.pts.filter(p => p.v != null).map(p => `<circle cx="${X(p.t)}" cy="${Y(p.v)}" r="2.4" fill="${s.color}"/>`).join('');
  });
  host.innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none">${g}${body}<line class="hxf-cx" y1="${m.t}" y2="${m.t + ph}" stroke="var(--mute)" stroke-dasharray="4 4" opacity="0"/><rect class="hxf-ch" x="${m.l}" y="${m.t}" width="${pw}" height="${ph}" fill="transparent"/></svg>`
    + `<div class="hxf-row" style="direction:rtl;margin-top:4px">${series.map(s => `<span class="hxf-pill" style="--c:${s.color}"><i class="hxf-dot"></i>${esc(s.name)}</span>`).join('')}</div><div class="hxf-tip" hidden></div>`;
  const chEl = host.querySelector('.hxf-ch'), cx = host.querySelector('.hxf-cx'), tip = host.querySelector('.hxf-tip'), svg = host.querySelector('svg');
  chEl.onpointermove = e => {
    const r = svg.getBoundingClientRect(), px = (e.clientX - r.left) / r.width * W, t = x0 + (px - m.l) / pw * (x1 - x0);
    let best = null; for (const p of series[0].pts) { if (!best || Math.abs(p.t - t) < Math.abs(best.t - t)) best = p; } if (!best) return;
    cx.setAttribute('x1', X(best.t)); cx.setAttribute('x2', X(best.t)); cx.setAttribute('opacity', 1);
    const rows = series.map(s => { let q = null; for (const p of s.pts) if (!q || Math.abs(p.t - best.t) < Math.abs(q.t - best.t)) q = p; return `<div><span style="color:${s.color}">●</span> ${esc(s.name)}: <b class="hxf-num">${fmt(q && q.v, id)}</b>${q && q.lo != null && q.lo !== q.hi ? ` <span class="hxf-lbl">(${fmt(q.lo, id)} – ${fmt(q.hi, id)})</span>` : ''}</div>`; }).join('');
    tip.hidden = false; tip.innerHTML = `<div class="hxf-lbl">${jWeek(best.t)} ${jFull(best.t)}</div>${rows}`;
    const hw = host.getBoundingClientRect().width, left = Math.min(Math.max(8, X(best.t) / W * hw - 90), hw - 190); tip.style.left = left + 'px'; tip.style.top = '4px';
  };
  chEl.onpointerleave = () => { cx.setAttribute('opacity', 0); tip.hidden = true; };
}

/* ========== mount ========== */
function mount(el) {
  if (!document.getElementById('hxf-css')) { const s = document.createElement('style'); s.id = 'hxf-css'; s.textContent = css; document.head.append(s); }
  el.classList.add('hxf');
  el.style.position = 'relative';
  el.innerHTML = `<div class="hxf-top"><nav class="hxf-nav" id="hxf-nav"></nav><span class="hxf-sp"></span><span class="hxf-pill" id="hxf-st"></span></div>
    <p class="hxf-sub" id="hxf-h2">در حال اتصال…</p>
    <div id="hxf-err" class="hxf-msg" hidden></div>
    <div id="hxf-view"></div>`;
  const $ = s => el.querySelector(s);
  const S = { tab: 'rates', item: 'usd', preset: '7d', bucket: 'raw', src: 'avg', order: 'desc', page: 0, from: null, to: null, meta: null, spiceKey: 't_usd', finBucket: 'raw', worldSrc: 'avg', q: '', token: '' };

  const toast = (m, e) => { const t = document.createElement('div'); t.className = 'hxf-toast' + (e ? ' e' : ''); t.textContent = m; el.append(t); setTimeout(() => t.remove(), 3800); };
  const showErr = m => { const e = $('#hxf-err'); e.hidden = !m; e.textContent = m || ''; };
  const getTok = () => { try { return localStorage.getItem(TOK_KEY) || ''; } catch { return ''; } };
  const setTok = t => { try { localStorage.setItem(TOK_KEY, t); } catch {} };
  const clearTok = () => { cache = {}; try { localStorage.removeItem(TOK_KEY); localStorage.removeItem(CKEY); } catch {} };

  /* ---------- API (رمز ورود دقیقاً مثل الگوی رمز مدیر در index.html: prompt یک‌بار، پاک‌کردن و پرسش دوباره روی 403) ---------- */
  let reading = false, used = [];
  const keyOf = (path, p) => { const q = { ...p }; if ('from' in q || 'to' in q) { delete q.from; delete q.to; q.range = S.preset === 'custom' ? S.from + '-' + S.to : S.preset; } return path + JSON.stringify(q); };
  /* fresh: خروجی اکسل همیشه از سرور می‌گیرد، نه از حافظه */
  async function api(path, params = {}, fresh) {
    if (!window.BZB_APP || fresh) return net(path, params);
    const k = keyOf(path, params);
    if (reading && cache[k]) { used.push({ k, path, params }); return JSON.parse(cache[k]); }
    const j = await net(path, params); remember(k, JSON.stringify(j)); return j;
  }
  async function net(path, params = {}, retried) {
    const qs = new URLSearchParams(params).toString(), url = API + path + (qs ? '?' + qs : '');
    for (let n = 0; n < 2; n++) {
      const c = new AbortController(), t = setTimeout(() => c.abort(), 25000);
      try {
        const r = await fetch(url, { headers: { authorization: 'Bearer ' + S.token }, signal: c.signal });
        const j = await r.json().catch(() => ({}));
        if (r.status === 403) {
          clearTok();
          if (retried) throw new Error('توکن نادرست است.');
          const nt = (prompt('توکن ورود نادرست است؛ دوباره وارد کنید:') || '').trim();
          if (!nt) throw new Error('توکن وارد نشد.');
          setTok(nt); S.token = nt;
          return net(path, params, true);
        }
        if (!r.ok) throw new Error(j.error || 'HTTP ' + r.status);
        return j;
      } catch (e) {
        if (/توکن/.test(e.message || '')) throw e;
        if (n === 1) throw new Error(e.name === 'AbortError' ? 'سرور دیر جواب داد' : e.message === 'Failed to fetch' ? 'به سرور نرسید (فیلترینگ/VPN؟)' : e.message);
        await sleep(1200);
      } finally { clearTimeout(t); }
    }
  }
  async function pageAll(path, params, key = 'rows', size = PAGE0, cb) {
    let off = 0, out = [], total = null;
    for (;;) { const j = await api(path, { ...params, limit: size, offset: off }, true); out = out.concat(j[key] || []); total = j.total ?? total; if (cb) cb(out.length, total); if (!(j[key] || []).length || (j[key] || []).length < size || (total != null && out.length >= total)) break; off += size; }
    return { rows: out, total };
  }
  const nm = id => NAMES[id] || ((S.meta && S.meta.items.find(i => i.id === id)) || {}).name || id;

  /* ---------- شیت‌های اکسل ---------- */
  async function itemSheet(id, r, cb) {
    const { rows } = await pageAll('/matrix', { item: id, from: r.from, to: r.to, order: 'asc' }, 'rows', 1000, cb);
    const srcs = [...new Set(rows.flatMap(x => Object.keys(x.vals)))].sort(), isb = id.startsWith('btc_'), f = id === 'brent' || (isb && id === 'btc_usd') ? XD : XI;
    return { name: nm(id), cols: [...tcols, ...(isb ? [] : [{ h: 'میانگین', w: 14, f }, { h: 'اطمینان ٪', w: 11 }, { h: 'تعداد منبع', w: 11 }]), ...srcs.map(s => ({ h: s, w: 16, f }))], rows: rows.map(x => [...trow(x.ts), ...(isb ? [] : [x.avg, x.conf, x.n]), ...srcs.map(s => x.vals[s] ?? null)]) };
  }
  const finCols = [{ h: 'نرخ نهایی', w: 15, f: XD }, { h: 'دلار مستقیم', w: 15, f: XD }, { h: 'تتر مستقیم', w: 15, f: XD }, { h: 'دلار از درهم', w: 15, f: XD }, { h: 'دلار از بیت‌کوین', w: 16, f: XD }, { h: 'برآورد حذف‌شده', w: 14 }, { h: 'اختلاف برآوردها', w: 14, f: XP }, { h: 'دلار ارزدیجیتال', w: 15, f: XI }];
  const finRow = x => [x.rate, x.usd_direct, x.usdt_direct, x.aed_val, x.btc_val, x.dropped || '', x.spread, x.ra];
  async function finalSheet(r) { const { rows } = await pageAll('/final', { from: r.from, to: r.to, order: 'asc' }, 'rows', 5000); return { name: 'نرخ نهایی بازاربان', cols: [...tcols, ...finCols], rows: rows.map(x => [...trow(x.ts), ...finRow(x)]) }; }
  const spCols = [{ h: 'زردچوبه (دلار/تن)', w: 18, f: XD }, { h: 'فلفل (دلار/تن)', w: 16, f: XD }, { h: 'دلار تومان مبنا', w: 15, f: XI }, { h: 'نرخ نهایی', w: 14, f: XD }, { h: 'INR→USD', w: 12 }, { h: 'زردچوبه (روپیه/۱۰۰کیلو)', w: 20, f: XD }, { h: 'فلفل (روپیه/کیلو)', w: 17, f: XD }, { h: 'قرارداد زردچوبه', w: 60 }, { h: 'قرارداد فلفل', w: 60 }];
  const spRow = x => [x.t_usd, x.p_usd, x.usd_toman, x.rate, x.inr_usd, x.t_inr, x.p_inr, x.t_contract, x.p_contract];
  async function spiceSheet(r) { const { rows } = await pageAll('/spice', { from: r.from, to: r.to, order: 'asc' }, 'rows', 5000); return { name: 'زردچوبه و فلفل', cols: [...tcols, ...spCols], rows: rows.map(x => [...trow(x.ts), ...spRow(x)]) }; }
  async function worldSheet(r) { const { rows } = await pageAll('/world', { from: r.from, to: r.to, order: 'asc', src: 'avg' }, 'rows', 5000); return { name: 'قیمت‌های جهانی', cols: [{ h: 'منبع', w: 12 }, { h: 'کالا', w: 30 }, { h: 'بازار', w: 16 }, { h: 'تاریخ قیمت', w: 13 }, { h: 'کمترین', w: 12, f: XD }, { h: 'بیشترین', w: 12, f: XD }, { h: 'واحد', w: 10 }, { h: 'اولین ثبت (شمسی)', w: 14 }, { h: 'ساعت', w: 10 }], rows: rows.map(x => [x.src, x.name, x.market, x.date, x.vmin, x.vmax, x.unit, jDate(x.seen), jTime(x.seen)]) }; }
  async function exportAll() {
    const r = range(), box = $('#hxf-expProg'); const set = t => { if (box) box.textContent = t; }; const sheets = [];
    try {
      for (const id of ORDER) { set('در حال دریافت: ' + nm(id) + '…'); const s = await itemSheet(id, r, (n, t) => set(`${nm(id)}: ${fa(n)} از ${fa(t ?? n)}`)); if (s.rows.length) sheets.push(s); }
      set('نرخ نهایی…'); sheets.push(await finalSheet(r)); set('زردچوبه و فلفل…'); sheets.push(await spiceSheet(r)); set('قیمت‌های جهانی…'); sheets.push(await worldSheet(r));
      set('ساخت فایل…'); download(xlsx(sheets), `bazarban-full_${stamp()}.xlsx`); set('انجام شد ✓'); toast('فایل اکسل کامل ساخته شد');
    } catch (e) { set('خطا: ' + e.message); toast(e.message, 1); }
  }

  /* ---------- بازه ---------- */
  function range() {
    const now = Date.now(); let f, t = now; const dayStart = () => { const p = jp(now + TEH); return jToMs(p.y, p.m, p.d); };
    switch (S.preset) { case 'today': f = dayStart(); break; case 'yday': t = dayStart(); f = t - 864e5; break; case '24h': f = now - 864e5; break; case '7d': f = now - 7 * 864e5; break; case '30d': f = now - 30 * 864e5; break; case 'all': f = 0; break; case 'custom': f = S.from ?? now - 7 * 864e5; t = S.to ?? now; break; default: f = now - 7 * 864e5; }
    return { from: f ? isoMs(f) : '0000', to: isoMs(t), days: (t - (f || t - 9e10)) / 864e5 };
  }
  const autoBucket = days => days <= 14 ? 'raw' : days <= 200 ? 'hour' : 'day';
  function rangeBar(extra = '') {
    const r = range(), PRE = [['today', 'امروز'], ['yday', 'دیروز'], ['24h', '۲۴ ساعت'], ['7d', '۷ روز'], ['30d', '۳۰ روز'], ['all', 'همه'], ['custom', 'بازه‌ی دلخواه']];
    const f = S.from ?? Date.now() - 7 * 864e5, t = S.to ?? Date.now();
    return `<div class="hxf-row"><span class="hxf-lbl">بازه</span><div class="hxf-seg" id="hxf-pre">${PRE.map(([k, l]) => `<button data-p="${k}" class="${S.preset === k ? 'on' : ''}">${l}</button>`).join('')}</div>
      ${S.preset === 'custom' ? `<span class="hxf-lbl">از</span>${picker('hxf-pf', f)}<span class="hxf-lbl">تا</span>${picker('hxf-pt', t)}<button class="hxf-btn sm p" id="hxf-applyR">اعمال</button>` : ''}${extra}</div>`;
  }
  function bindRange(re) {
    const pre = $('#hxf-pre'); if (pre) pre.onclick = e => { const p = e.target.dataset.p; if (!p) return; S.preset = p; S.page = 0; re(); };
    const a = $('#hxf-applyR'); if (a) a.onclick = () => { S.from = readPicker('hxf-pf'); S.to = readPicker('hxf-pt'); S.page = 0; re(); };
  }
  const readPicker = id => { const g = k => +$(`#${id} [data-k=${k}]`).value, y = g('y'), m = g('m'); let d = g('d'); while (d > 28) { const p = jp(jToMs(y, m, d) + TEH); if (p.m === m && p.d === d) break; d--; } return jToMs(y, m, d, g('h'), g('n')); };

  /* ---------- نماها ---------- */
  const TABS = [['rates', 'نرخ‌ها'], ['final', 'نرخ نهایی'], ['spice', 'زردچوبه و فلفل'], ['snap', 'لحظه‌ای'], ['src', 'منابع و سلامت'], ['world', 'قیمت‌های جهانی'], ['export', 'خروجی کامل']];
  function nav() { $('#hxf-nav').innerHTML = TABS.map(([k, l]) => `<button data-t="${k}" class="${S.tab === k ? 'on' : ''}">${l}</button>`).join(''); }
  $('#hxf-nav').onclick = e => { const t = e.target.dataset.t; if (t) { S.tab = t; S.page = 0; nav(); render(); } };
  const V = () => $('#hxf-view');
  function statsHtml(pts, id, extra = []) {
    const v = pts.filter(p => p.v != null); if (!v.length) return '';
    const lows = v.map(p => p.lo ?? p.v), highs = v.map(p => p.hi ?? p.v), first = v[0].v, last = v[v.length - 1].v, ch = last - first, pc = first ? ch / first * 100 : 0, mean = v.reduce((s, p) => s + p.v, 0) / v.length;
    const lo = Math.min(...lows), hi = Math.max(...highs), tl = v[lows.indexOf(lo)].t, th = v[highs.indexOf(hi)].t;
    const cards = [['آخرین', fmt(last, id), jFull(v[v.length - 1].t)], ['کمترین', fmt(lo, id), jFull(tl)], ['بیشترین', fmt(hi, id), jFull(th)], ['میانگین', fmt(mean, id), fa(v.length) + ' نقطه'], ['تغییر بازه', `<span class="${ch >= 0 ? 'hxf-up' : 'hxf-dn'}">${ch >= 0 ? '▲' : '▼'} ${fmt(Math.abs(ch), id)}</span>`, fa(Math.abs(pc).toFixed(2)) + '٪'], ...extra];
    return `<div class="hxf-stats">${cards.map(([a, b, c]) => `<div class="hxf-stat"><small>${a}</small><b class="hxf-num">${b}</b><em>${c}</em></div>`).join('')}</div>`;
  }
  function pager(total, size) { const pages = Math.max(1, Math.ceil(total / size)); return `<div class="hxf-pg"><button class="hxf-btn sm" data-pg="-1" ${S.page <= 0 ? 'disabled' : ''}>قبلی</button><span>صفحه ${fa(S.page + 1)} از ${fa(pages)} · ${fa(total)} ردیف</span><button class="hxf-btn sm" data-pg="1" ${S.page >= pages - 1 ? 'disabled' : ''}>بعدی</button></div>`; }
  function bindPager(re) { labelCells(); el.querySelectorAll('[data-pg]').forEach(b => b.onclick = () => { S.page += +b.dataset.pg; re(); }); }
  /* روی موبایل جدول به کارت تبدیل می‌شه؛ این تابع عنوان هر ستون رو از th روی td همون ستون می‌ذاره تا CSS بتونه نشونش بده */
  function labelCells() { el.querySelectorAll('.hxf-tbl table').forEach(t => { const heads = [...t.querySelectorAll('thead th')].map(th => th.textContent.trim()); t.querySelectorAll('tbody tr').forEach(tr => { [...tr.children].forEach((td, i) => { if (heads[i]) td.dataset.label = heads[i]; }); }); }); }

  async function viewRates() {
    const id = S.item, r = range(), isb = id.startsWith('btc_'), b = S.bucket === 'raw' ? autoBucket(r.days) : S.bucket;
    const srcs = (S.meta.sources || []).filter(x => x.item === id).map(x => x.src);
    V().innerHTML = `<div class="hxf-panel"><div class="hxf-chips" id="hxf-items">${ORDER.map(k => `<button class="hxf-chip ${k === id ? 'on' : ''}" data-i="${k}">${nm(k)}</button>`).join('')}</div>
      <div class="hxf-row">${rangeBar('')}</div>
      <div class="hxf-row"><span class="hxf-lbl">جدول</span><div class="hxf-seg" id="hxf-bk"><button data-b="raw" class="${S.bucket === 'raw' ? 'on' : ''}">هر ثبت (۱۵ دقیقه)</button><button data-b="hour" class="${S.bucket === 'hour' ? 'on' : ''}">ساعتی</button><button data-b="day" class="${S.bucket === 'day' ? 'on' : ''}">روزانه</button></div>
      ${isb ? '' : `<span class="hxf-lbl">منبع</span><select id="hxf-srcSel"><option value="avg">میانگین بازاربان</option>${srcs.map(s => `<option ${S.src === s ? 'selected' : ''}>${esc(s)}</option>`).join('')}</select>`}
      <span class="hxf-sp"></span><button class="hxf-btn sm" id="hxf-ordB">${S.order === 'desc' ? 'جدیدترین بالا' : 'قدیمی‌ترین بالا'}</button><button class="hxf-btn sm p" id="hxf-xl">اکسل</button><button class="hxf-btn sm" id="hxf-cs">CSV</button></div></div>
      <div id="hxf-stats"></div><div class="hxf-panel"><h2>نمودار ${nm(id)} <span class="hxf-lbl" id="hxf-cinfo"></span></h2><div class="hxf-chartbox" id="hxf-chart"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div></div>
      <div class="hxf-panel"><h2>جدول دقیق <span class="hxf-lbl" id="hxf-tinfo"></span></h2><div id="hxf-tbl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div></div>`;
    $('#hxf-items').onclick = e => { const k = e.target.dataset.i; if (k) { S.item = k; S.src = 'avg'; S.page = 0; render(); } };
    bindRange(render); $('#hxf-bk').onclick = e => { const k = e.target.dataset.b; if (k) { S.bucket = k; S.page = 0; render(); } };
    const sel = $('#hxf-srcSel'); if (sel) sel.onchange = () => { S.src = sel.value; S.page = 0; render(); };
    $('#hxf-ordB').onclick = () => { S.order = S.order === 'desc' ? 'asc' : 'desc'; S.page = 0; render(); };
    $('#hxf-xl').onclick = async () => { try { toast('در حال ساخت فایل…'); const s = await itemSheet(id, r); const sums = await api('/sources', { item: id, from: r.from, to: r.to }); const sh2 = { name: 'خلاصه منابع', cols: [{ h: 'منبع', w: 18 }, { h: 'تعداد ثبت', w: 11 }, { h: 'موفق', w: 9 }, { h: 'موفقیت ٪', w: 11, f: XP }, { h: 'کمترین', w: 14, f: XD }, { h: 'بیشترین', w: 14, f: XD }, { h: 'میانگین', w: 14, f: XD }, { h: 'اولین (شمسی)', w: 13 }, { h: 'آخرین (شمسی)', w: 13 }], rows: (sums.rows || []).map(x => [x.src, x.n, x.okn, x.n ? x.okn / x.n : null, x.lo, x.hi, x.av, jDate(x.a) + ' ' + jTime(x.a), jDate(x.b) + ' ' + jTime(x.b)]) }; download(xlsx([s, sh2]), `bazarban-${id}_${stamp()}.xlsx`); toast('فایل اکسل آماده شد'); } catch (e) { toast(e.message, 1); } };
    $('#hxf-cs').onclick = async () => { try { const s = await itemSheet(id, r); download(csv(s), `bazarban-${id}_${stamp()}.csv`); } catch (e) { toast(e.message, 1); } };
    try {
      let pts = []; const sers = [];
      if (isb) { const j = await api('/matrix', { item: id, from: r.from, to: r.to, order: 'asc', limit: 1000 }); pts = j.rows.map(x => { const v = Object.values(x.vals).filter(n => n != null); return { t: x.ts, v: v.length ? v.reduce((s, n) => s + n, 0) / v.length : null, lo: v.length ? Math.min(...v) : null, hi: v.length ? Math.max(...v) : null }; }); sers.push({ name: 'میانگین منابع', color: 'var(--acc)', pts }); }
      else { const cb = b === 'raw' ? 'raw' : b, j = await api('/series', { item: id, src: 'avg', from: r.from, to: r.to, bucket: cb, order: 'asc', limit: 5000 }); pts = j.rows.map(x => ({ t: x.ts, v: x.v, lo: x.lo ?? null, hi: x.hi ?? null })); sers.push({ name: 'میانگین بازاربان', color: 'var(--acc)', pts });
        if (S.src !== 'avg') { const k = await api('/series', { item: id, src: S.src, from: r.from, to: r.to, bucket: cb, order: 'asc', limit: 5000 }); sers.push({ name: S.src, color: '#fbbf24', pts: k.rows.map(x => ({ t: x.ts, v: x.v })) }); } }
      $('#hxf-stats').innerHTML = statsHtml(pts, id); $('#hxf-cinfo').textContent = pts.length ? `${fa(pts.length)} نقطه · ${b === 'raw' ? 'هر ثبت' : b === 'hour' ? 'میانگین ساعتی' : 'میانگین روزانه'}` : ''; chart($('#hxf-chart'), sers, id);
    } catch (e) { $('#hxf-chart').innerHTML = ''; showErr(e.message); }
    try {
      const size = PAGE, off = S.page * size;
      if (S.bucket === 'raw') {
        const j = await api('/matrix', { item: id, from: r.from, to: r.to, order: S.order, limit: size, offset: off }); $('#hxf-tinfo').textContent = `کل: ${fa(j.total)} ثبت`;
        const rows = j.rows, cols = j.sources;
        $('#hxf-tbl').innerHTML = rows.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">زمان (تهران)</th>${isb ? '' : '<th>میانگین</th><th>تغییر</th><th>اطمینان</th><th>منابع</th>'}${cols.map(s => `<th class="hxf-ltr">${esc(s)}</th>`).join('')}</tr></thead><tbody>${rows.map((x, i) => { const vs = Object.values(x.vals).filter(n => n != null), mn = Math.min(...vs), mx = Math.max(...vs), nx = rows[i + 1], d = !isb && S.order === 'desc' && nx && nx.avg != null && x.avg != null ? x.avg - nx.avg : null, avg = isb ? null : x.avg; return `<tr><td class="t"><b class="hxf-num">${fa(jDate(x.ts))}</b> <span class="hxf-num">${fa(jTime(x.ts))}</span><div class="hxf-lbl" style="line-height:1.2">${jWeek(x.ts)}</div></td>${isb ? '' : `<td class="hxf-num"><b>${fmt(avg, id)}</b></td><td class="hxf-num ${d > 0 ? 'hxf-up' : d < 0 ? 'hxf-dn' : ''}">${d == null ? '' : (d > 0 ? '▲ ' : d < 0 ? '▼ ' : '') + fmt(Math.abs(d), id)}</td><td class="hxf-num">${x.conf == null ? '—' : fa(x.conf) + '٪'}</td><td class="hxf-num">${x.n == null ? '—' : fa(x.n)}</td>`}${cols.map(s => { const v = x.vals[s]; return v == null ? `<td class="hxf-na" title="در این ثبت جواب نداد">—</td>` : `<td class="hxf-num ${vs.length > 1 && v === mn ? 'hxf-lo' : vs.length > 1 && v === mx ? 'hxf-hi' : ''}">${fmt(v, id)}</td>`; }).join('')}</tr>`; }).join('')}</tbody></table></div>${pager(j.total, size)}<p class="hxf-lbl" style="margin-top:6px"><span class="hxf-lo">سبز</span> = کمترین منبع هر ردیف · <span class="hxf-hi">قرمز</span> = بیشترین منبع · «—» یعنی آن منبع در آن ثبت جواب نداده.</p>` : '<div class="hxf-empty">داده‌ای در این بازه نیست</div>'; bindPager(render);
      } else {
        const src = isb ? 'avg' : S.src, j = await api('/series', { item: id, src: isb ? 'avg' : src, from: r.from, to: r.to, bucket: S.bucket, order: S.order, limit: 5000 }), rows = j.rows; $('#hxf-tinfo').textContent = `${fa(rows.length)} بازه`;
        const show = rows.slice(off, off + size);
        $('#hxf-tbl').innerHTML = rows.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">${S.bucket === 'hour' ? 'ساعت (تهران)' : 'روز (شمسی)'}</th><th>میانگین</th><th>کمترین</th><th>بیشترین</th><th>تعداد ثبت</th></tr></thead><tbody>${show.map(x => `<tr><td class="t hxf-num"><b>${fa(x.b)}</b></td><td class="hxf-num"><b>${fmt(x.v, id)}</b></td><td class="hxf-num hxf-lo">${fmt(x.lo, id)}</td><td class="hxf-num hxf-hi">${fmt(x.hi, id)}</td><td class="hxf-num">${fa(x.c)}</td></tr>`).join('')}</tbody></table></div>${pager(rows.length, size)}` : '<div class="hxf-empty">داده‌ای در این بازه نیست</div>'; bindPager(render);
      }
    } catch (e) { $('#hxf-tbl').innerHTML = ''; showErr(e.message); }
  }

  async function viewFinal() {
    const r = range(), b = S.finBucket === 'raw' ? 'raw' : S.finBucket, size = PAGE;
    V().innerHTML = `<div class="hxf-panel">${rangeBar('')}<div class="hxf-row"><span class="hxf-lbl">جدول</span><div class="hxf-seg" id="hxf-bk"><button data-b="raw" class="${b === 'raw' ? 'on' : ''}">هر ثبت</button><button data-b="hour" class="${b === 'hour' ? 'on' : ''}">ساعتی</button><button data-b="day" class="${b === 'day' ? 'on' : ''}">روزانه</button></div><span class="hxf-sp"></span><button class="hxf-btn sm" id="hxf-ordB">${S.order === 'desc' ? 'جدیدترین بالا' : 'قدیمی‌ترین بالا'}</button><button class="hxf-btn sm p" id="hxf-xl">اکسل</button><button class="hxf-btn sm" id="hxf-cs">CSV</button></div></div><div id="hxf-stats"></div>
      <div class="hxf-panel"><h2>نمودار نرخ نهایی بازاربان و چهار برآورد</h2><div class="hxf-chartbox" id="hxf-chart"></div></div><div class="hxf-panel"><h2>جدول دقیق <span class="hxf-lbl" id="hxf-tinfo"></span></h2><div id="hxf-tbl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div>
      <p class="hxf-lbl" style="margin-top:8px">نرخ نهایی = میانگین ۴ برآورد (دلار مستقیم، تتر مستقیم، دلار از درهم، دلار از بیت‌کوین) پس از حذف برآوردی که بیش از ۵٪ از میانه فاصله دارد؛ همان فرمول ربات.</p></div>`;
    bindRange(render); $('#hxf-bk').onclick = e => { const k = e.target.dataset.b; if (k) { S.finBucket = k; S.page = 0; render(); } }; $('#hxf-ordB').onclick = () => { S.order = S.order === 'desc' ? 'asc' : 'desc'; S.page = 0; render(); };
    $('#hxf-xl').onclick = async () => { try { toast('در حال ساخت فایل…'); download(xlsx([await finalSheet(r)]), `bazarban-final_${stamp()}.xlsx`); } catch (e) { toast(e.message, 1); } }; $('#hxf-cs').onclick = async () => { try { download(csv(await finalSheet(r)), `bazarban-final_${stamp()}.csv`); } catch (e) { toast(e.message, 1); } };
    try {
      const cb = autoBucket(r.days), j = await api('/final', { from: r.from, to: r.to, bucket: cb, order: 'asc', limit: 5000 }); const R = j.rows, cols = [['rate', 'نرخ نهایی', 'var(--acc)'], ['usd_direct', 'دلار مستقیم', '#60a5fa'], ['usdt_direct', 'تتر مستقیم', '#fbbf24'], ['aed_val', 'از درهم', '#a78bfa'], ['btc_val', 'از بیت‌کوین', 'var(--down,#f87171)']];
      const sers = cols.map(([k, n, c]) => ({ name: n, color: c, pts: R.map(x => ({ t: x.ts, v: x[k], lo: cb === 'raw' ? null : x[k + '_lo'], hi: cb === 'raw' ? null : x[k + '_hi'] })) }));
      $('#hxf-stats').innerHTML = statsHtml(sers[0].pts, 'usd'); chart($('#hxf-chart'), sers, 'usd');
    } catch (e) { showErr(e.message); }
    try {
      const off = S.page * size;
      if (b === 'raw') {
        const j = await api('/final', { from: r.from, to: r.to, order: S.order, limit: size, offset: off }); $('#hxf-tinfo').textContent = `کل: ${fa(j.total)} ثبت`;
        $('#hxf-tbl').innerHTML = j.rows.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">زمان (تهران)</th><th>نرخ نهایی</th><th>دلار مستقیم</th><th>تتر مستقیم</th><th>دلار از درهم</th><th>دلار از بیت‌کوین</th><th>حذف‌شده</th><th>اختلاف</th><th>دلار ارزدیجیتال</th></tr></thead><tbody>${j.rows.map(x => `<tr><td class="t"><b class="hxf-num">${fa(jDate(x.ts))}</b> <span class="hxf-num">${fa(jTime(x.ts))}</span></td><td class="hxf-num"><b>${fmt(x.rate)}</b></td><td class="hxf-num">${fmt(x.usd_direct)}</td><td class="hxf-num">${fmt(x.usdt_direct)}</td><td class="hxf-num">${fmt(x.aed_val)}</td><td class="hxf-num">${fmt(x.btc_val)}</td><td>${esc(x.dropped || '—')}</td><td class="hxf-num">${x.spread == null ? '—' : fa((x.spread * 100).toFixed(2)) + '٪'}</td><td class="hxf-num">${fmt(x.ra)}</td></tr>`).join('')}</tbody></table></div>${pager(j.total, size)}` : '<div class="hxf-empty">داده‌ای نیست</div>'; bindPager(render);
      } else {
        const j = await api('/final', { from: r.from, to: r.to, bucket: b, order: S.order, limit: 5000 }), R = j.rows; $('#hxf-tinfo').textContent = fa(R.length) + ' بازه';
        $('#hxf-tbl').innerHTML = R.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">${b === 'hour' ? 'ساعت (تهران)' : 'روز'}</th><th>میانگین نرخ نهایی</th><th>کمترین</th><th>بیشترین</th><th>میانگین دلار مستقیم</th><th>میانگین تتر</th><th>تعداد ثبت</th></tr></thead><tbody>${R.slice(off, off + size).map(x => `<tr><td class="t hxf-num"><b>${fa(x.b)}</b></td><td class="hxf-num"><b>${fmt(x.rate)}</b></td><td class="hxf-num hxf-lo">${fmt(x.rate_lo)}</td><td class="hxf-num hxf-hi">${fmt(x.rate_hi)}</td><td class="hxf-num">${fmt(x.usd_direct)}</td><td class="hxf-num">${fmt(x.usdt_direct)}</td><td class="hxf-num">${fa(x.c)}</td></tr>`).join('')}</tbody></table></div>${pager(R.length, size)}` : '<div class="hxf-empty">داده‌ای نیست</div>'; bindPager(render);
      }
    } catch (e) { showErr(e.message); }
  }

  async function viewSpice() {
    const r = range(), size = PAGE, K = [['t_usd', 'زردچوبه (دلار/تن)', '#fbbf24'], ['p_usd', 'فلفل سیاه (دلار/تن)', '#a78bfa'], ['usd_toman', 'دلار تومان مبنای محاسبه', 'var(--acc)']];
    V().innerHTML = `<div class="hxf-panel">${rangeBar('')}<div class="hxf-row"><div class="hxf-chips" id="hxf-sk">${K.map(([k, n]) => `<button class="hxf-chip ${S.spiceKey === k ? 'on' : ''}" data-k="${k}">${n}</button>`).join('')}</div><span class="hxf-sp"></span><button class="hxf-btn sm" id="hxf-ordB">${S.order === 'desc' ? 'جدیدترین بالا' : 'قدیمی‌ترین بالا'}</button><button class="hxf-btn sm p" id="hxf-xl">اکسل</button><button class="hxf-btn sm" id="hxf-cs">CSV</button></div></div><div id="hxf-stats"></div>
      <div class="hxf-panel"><h2>نمودار</h2><div class="hxf-chartbox" id="hxf-chart"></div></div><div class="hxf-panel"><h2>جدول دقیق <span class="hxf-lbl" id="hxf-tinfo"></span></h2><div id="hxf-tbl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div><p class="hxf-lbl" style="margin-top:8px">قیمت NCDEX هند به روپیه است و با نرخ INR→USD به دلار/تن تبدیل می‌شود.</p></div>`;
    bindRange(render); $('#hxf-sk').onclick = e => { const k = e.target.dataset.k; if (k) { S.spiceKey = k; render(); } }; $('#hxf-ordB').onclick = () => { S.order = S.order === 'desc' ? 'asc' : 'desc'; S.page = 0; render(); };
    $('#hxf-xl').onclick = async () => { try { download(xlsx([await spiceSheet(r)]), `bazarban-spice_${stamp()}.xlsx`); } catch (e) { toast(e.message, 1); } }; $('#hxf-cs').onclick = async () => { try { download(csv(await spiceSheet(r)), `bazarban-spice_${stamp()}.csv`); } catch (e) { toast(e.message, 1); } };
    try {
      const j = await api('/spice', { from: r.from, to: r.to, order: 'asc', limit: 5000, bucket: autoBucket(r.days) === 'raw' ? 'raw' : autoBucket(r.days) }), k = S.spiceKey, meta = K.find(x => x[0] === k), pts = j.rows.filter(x => x[k] != null || x[k + '_lo'] != null).map(x => ({ t: x.ts, v: x[k], lo: x[k + '_lo'] ?? null, hi: x[k + '_hi'] ?? null }));
      $('#hxf-stats').innerHTML = statsHtml(pts, k === 'usd_toman' ? 'usd' : 'brent'); chart($('#hxf-chart'), [{ name: meta[1], color: meta[2], pts }], k === 'usd_toman' ? 'usd' : 'x');
    } catch (e) { showErr(e.message); }
    try {
      const off = S.page * size, j = await api('/spice', { from: r.from, to: r.to, order: S.order, limit: size, offset: off }); $('#hxf-tinfo').textContent = `کل: ${fa(j.total)} ثبت`;
      $('#hxf-tbl').innerHTML = j.rows.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">زمان (تهران)</th><th>زردچوبه $/تن</th><th>فلفل $/تن</th><th>دلار مبنا (تومان)</th><th>نرخ نهایی</th><th>INR→USD</th><th>زردچوبه (روپیه/۱۰۰kg)</th><th>فلفل (روپیه/kg)</th></tr></thead><tbody>${j.rows.map(x => `<tr><td class="t"><b class="hxf-num">${fa(jDate(x.ts))}</b> <span class="hxf-num">${fa(jTime(x.ts))}</span></td><td class="hxf-num"><b>${fmt(x.t_usd, 'brent')}</b></td><td class="hxf-num"><b>${fmt(x.p_usd, 'brent')}</b></td><td class="hxf-num">${fmt(x.usd_toman)}</td><td class="hxf-num">${fmt(x.rate)}</td><td class="hxf-num">${x.inr_usd == null ? '—' : fa(x.inr_usd)}</td><td class="hxf-num">${fmt(x.t_inr, 'brent')}</td><td class="hxf-num">${fmt(x.p_inr, 'brent')}</td></tr>`).join('')}</tbody></table></div>${pager(j.total, size)}` : '<div class="hxf-empty">داده‌ای نیست</div>'; bindPager(render);
    } catch (e) { showErr(e.message); }
  }

  async function viewSnap() {
    const now = S.snapAt ?? Date.now();
    V().innerHTML = `<div class="hxf-panel"><h2>قیمت‌ها در یک لحظه‌ی مشخص</h2><p class="hxf-lbl" style="margin-bottom:10px">تاریخ شمسی و ساعت (به وقت تهران) را انتخاب کن؛ آخرین ثبت قبل از آن لحظه نشان داده می‌شود.</p>
      <div class="hxf-row">${picker('hxf-ps', now)}<button class="hxf-btn p" id="hxf-go">نمایش</button><button class="hxf-btn sm" data-q="0">همین الان</button><button class="hxf-btn sm" data-q="1">۱ ساعت پیش</button><button class="hxf-btn sm" data-q="6">۶ ساعت پیش</button><button class="hxf-btn sm" data-q="24">دیروز همین ساعت</button><button class="hxf-btn sm" id="hxf-xl" disabled>اکسل</button></div></div><div id="hxf-out"></div>`;
    const iso2 = ts => jDate(ts) + ' ' + jTime(ts);
    const go = async () => {
      const at = readPicker('hxf-ps'); S.snapAt = at; $('#hxf-out').innerHTML = '<div class="hxf-empty"><span class="hxf-spinner"></span></div>';
      try {
        const j = await api('/snapshot', { ts: isoMs(at) }); if (!j.run) { $('#hxf-out').innerHTML = `<div class="hxf-empty">قبل از این زمان داده‌ای ثبت نشده است.${j.next ? '<br>اولین ثبت: ' + fa(jFull(j.next)) : ''}</div>`; return; }
        const diff = Math.round((at - new Date(j.run)) / 6e4), f = j.final, sp = j.spice, items = [...j.items].sort((a, b) => ORDER.indexOf(a.id) - ORDER.indexOf(b.id));
        const btcT = j.btc.filter(x => x.kind === 'toman'), btcU = j.btc.filter(x => x.kind === 'usd');
        const tbl = (id, rows) => `<table><tbody>${rows.map(s => { const vs = rows.map(x => x.v).filter(v => v != null), mn = Math.min(...vs), mx = Math.max(...vs); return `<tr><td class="hxf-ltr" style="text-align:start">${esc(s.s)}</td><td class="hxf-num ${s.v != null && vs.length > 1 && s.v === mn ? 'hxf-lo' : s.v === mx && vs.length > 1 ? 'hxf-hi' : ''}">${s.v == null || s.ok === false ? '<span class="hxf-na">جواب نداد</span>' : fmt(s.v, id)}</td></tr>`; }).join('')}</tbody></table>`;
        $('#hxf-out').innerHTML = `<div class="hxf-stats"><div class="hxf-stat"><small>ثبت انتخاب‌شده</small><b class="hxf-num" style="font-size:15px">${fa(jDate(j.run))} ${fa(jTime(j.run))}</b><em>${jWeek(j.run)}</em></div><div class="hxf-stat"><small>فاصله با لحظه‌ی درخواستی</small><b>${diff <= 0 ? 'همان لحظه' : fa(diff) + ' دقیقه قبل‌تر'}</b><em>${j.next ? 'ثبت بعدی: ' + fa(jTime(j.next)) : ''}</em></div>${f ? `<div class="hxf-stat"><small>نرخ نهایی بازاربان</small><b class="hxf-num">${fmt(f.rate)}</b><em>${f.dropped ? 'حذف‌شده: ' + esc(f.dropped) : 'بدون حذف'}</em></div>` : ''}${sp ? `<div class="hxf-stat"><small>زردچوبه / فلفل ($/تن)</small><b class="hxf-num" style="font-size:16px">${fmt(sp.t_usd, 'brent')} / ${fmt(sp.p_usd, 'brent')}</b><em>ثبت ${fa(jTime(sp.ts))}</em></div>` : ''}</div>
          <div class="hxf-cards">${items.map(i => `<div class="hxf-card"><h3>${esc(i.name)}<span class="hxf-lbl">${uni(i.id)}</span></h3><div class="big hxf-num">${fmt(i.avg, i.id)}</div><div class="hxf-lbl" style="margin-bottom:6px">${i.conf != null ? `اطمینان ${fa(i.conf)}٪ · ` : ''}${i.n != null ? fa(i.n) + ' منبع' : 'فقط میانگین ثبت شده'}</div>${i.sources.length ? tbl(i.id, i.sources) : ''}</div>`).join('')}
          ${btcT.length ? `<div class="hxf-card"><h3>بیت‌کوین (تومان)</h3>${tbl('btc_toman', btcT.map(x => ({ s: x.src, v: x.v })))}</div>` : ''}${btcU.length ? `<div class="hxf-card"><h3>بیت‌کوین (دلار)</h3>${tbl('btc_usd', btcU.map(x => ({ s: x.src, v: x.v })))}</div>` : ''}
          ${f ? `<div class="hxf-card"><h3>اجزای نرخ نهایی</h3><table><tbody>${[['دلار مستقیم', f.usd_direct], ['تتر مستقیم', f.usdt_direct], ['دلار از درهم', f.aed_val], ['دلار از بیت‌کوین', f.btc_val], ['میانگین دلار (با درهم و BTC)', f.usd_avg], ['میانگین تتر (با درهم و BTC)', f.usdt_avg]].map(([a, b]) => `<tr><td style="text-align:start">${a}</td><td class="hxf-num">${fmt(b)}</td></tr>`).join('')}</tbody></table></div>` : ''}`;
        const x = $('#hxf-xl'); x.disabled = false; x.onclick = () => { const s1 = { name: 'نمای لحظه‌ای', cols: [{ h: 'کالا', w: 22 }, { h: 'منبع', w: 20 }, { h: 'مقدار', w: 16, f: XD }, { h: 'وضعیت', w: 12 }, { h: 'زمان ثبت', w: 22 }], rows: [...items.flatMap(i => [[i.name, 'میانگین بازاربان', i.avg, '', iso2(j.run)], ...i.sources.map(s => [i.name, s.s, s.v, s.ok ? 'موفق' : 'ناموفق', iso2(j.run)])]), ...j.btc.map(bx => [bx.kind === 'toman' ? 'بیت‌کوین (تومان)' : 'بیت‌کوین (دلار)', bx.src, bx.v, 'موفق', iso2(j.run)])] };
          const s2 = { name: 'نرخ نهایی', cols: [{ h: 'مورد', w: 28 }, { h: 'مقدار', w: 16, f: XD }], rows: f ? [['نرخ نهایی', f.rate], ['دلار مستقیم', f.usd_direct], ['تتر مستقیم', f.usdt_direct], ['دلار از درهم', f.aed_val], ['دلار از بیت‌کوین', f.btc_val], ['برآورد حذف‌شده', f.dropped || '—']] : [] }; download(xlsx([s1, s2]), `bazarban-snapshot_${stamp()}.xlsx`); };
      } catch (e) { $('#hxf-out').innerHTML = ''; showErr(e.message); }
    };
    $('#hxf-go').onclick = go; el.querySelectorAll('[data-q]').forEach(b => b.onclick = () => { const t = Date.now() - (+b.dataset.q) * 36e5; S.snapAt = t; viewSnap(); }); go();
  }

  async function viewSrc() {
    const r = range(), id = S.item;
    V().innerHTML = `<div class="hxf-panel"><div class="hxf-chips" id="hxf-items">${ORDER.filter(k => !k.startsWith('btc_')).map(k => `<button class="hxf-chip ${k === id ? 'on' : ''}" data-i="${k}">${nm(k)}</button>`).join('')}</div><div class="hxf-row">${rangeBar('')}</div></div>
      <div class="hxf-panel"><h2>عملکرد هر منبع <span class="hxf-lbl">(فقط از زمان شروع ثبت جزئیات)</span></h2><div id="hxf-tbl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div></div><div class="hxf-panel"><h2>وضعیت زنده‌ی منابع و تغییرات روشن/خاموش</h2><div id="hxf-hl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div></div>`;
    $('#hxf-items').onclick = e => { const k = e.target.dataset.i; if (k) { S.item = k; render(); } }; bindRange(render);
    try { const j = await api('/sources', { item: id, from: r.from, to: r.to }); $('#hxf-tbl').innerHTML = j.rows.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">منبع</th><th>تعداد ثبت</th><th>موفقیت</th><th>کمترین</th><th>بیشترین</th><th>میانگین</th><th>اولین ثبت</th><th>آخرین ثبت</th></tr></thead><tbody>${j.rows.map(x => { const p = x.n ? x.okn / x.n * 100 : 0; return `<tr><td class="t hxf-ltr"><b>${esc(x.src)}</b></td><td class="hxf-num">${fa(x.n)}</td><td><div class="hxf-row" style="justify-content:center;flex-wrap:nowrap"><div class="hxf-bar" style="width:70px"><i style="width:${p}%;background:${p > 90 ? 'var(--up,#087a4f)' : p > 60 ? '#fbbf24' : 'var(--down,#c8243f)'}"></i></div><span class="hxf-num">${fa(p.toFixed(0))}٪</span></div></td><td class="hxf-num hxf-lo">${fmt(x.lo, id)}</td><td class="hxf-num hxf-hi">${fmt(x.hi, id)}</td><td class="hxf-num">${fmt(x.av, id)}</td><td class="hxf-num">${fa(jDate(x.a))} ${fa(jTime(x.a).slice(0, 5))}</td><td class="hxf-num">${fa(jDate(x.b))} ${fa(jTime(x.b).slice(0, 5))}</td></tr>`; }).join('')}</tbody></table></div>` : '<div class="hxf-empty">برای این بازه جزئیات منبع ثبت نشده است</div>'; labelCells(); } catch (e) { showErr(e.message); }
    try {
      const h = await api('/health'); const L = Object.entries(h.live || {}).sort(([a], [b]) => a.localeCompare(b)), bad = L.filter(([, v]) => !v.worked);
      $('#hxf-hl').innerHTML = `<div class="hxf-row" style="margin-bottom:10px"><span class="hxf-pill" style="--c:var(--up,#087a4f)"><i class="hxf-dot"></i>${fa(L.length - bad.length)} منبع سالم</span><span class="hxf-pill" style="--c:var(--down,#c8243f)"><i class="hxf-dot"></i>${fa(bad.length)} منبع ناسالم</span></div>
        <div class="hxf-tbl" style="max-height:320px"><table><thead><tr><th class="t">منبع</th><th>وضعیت</th><th>شکست‌های پیاپی/کل</th></tr></thead><tbody>${L.map(([k, v]) => `<tr><td class="t hxf-ltr">${esc(k)}</td><td><span class="hxf-pill" style="--c:${v.worked ? 'var(--up,#087a4f)' : 'var(--down,#c8243f)'}"><i class="hxf-dot"></i>${v.worked ? 'سالم' : 'قطع'}</span></td><td class="hxf-num">${fa(v.fails)}</td></tr>`).join('')}</tbody></table></div>
        <h3 style="margin:14px 0 6px;font-size:13.5px;color:var(--mute)">آخرین تغییرات (قطع/وصل شدن منابع)</h3>${h.flips.length ? `<div class="hxf-tbl" style="max-height:220px"><table><tbody>${h.flips.map(f => `<tr><td class="t hxf-num">${fa(jDate(f.ts))} ${fa(jTime(f.ts))}</td><td class="hxf-ltr">${esc(f.key)}</td><td>${f.worked ? '<span class="hxf-up">دوباره وصل شد</span>' : '<span class="hxf-dn">قطع شد</span>'}</td></tr>`).join('')}</tbody></table></div>` : '<div class="hxf-lbl">تغییری ثبت نشده است.</div>'}`;
      labelCells();
    } catch (e) { $('#hxf-hl').innerHTML = ''; }
  }

  async function viewWorld() {
    const r = range(), size = PAGE;
    V().innerHTML = `<div class="hxf-panel">${rangeBar('')}<div class="hxf-row"><div class="hxf-seg" id="hxf-ws">${[['avg', 'همه'], ['arm_pk', 'پاکستان (ARM)'], ['govi', 'سریلانکا (Govi)']].map(([k, l]) => `<button data-w="${k}" class="${S.worldSrc === k ? 'on' : ''}">${l}</button>`).join('')}</div><input id="hxf-wq" placeholder="جستجو در کالا و بازار" value="${esc(S.q)}" style="min-width:200px"><span class="hxf-sp"></span><button class="hxf-btn sm p" id="hxf-xl">اکسل</button></div></div><div class="hxf-panel"><div id="hxf-tbl"><div class="hxf-empty"><span class="hxf-spinner"></span></div></div><p class="hxf-lbl" style="margin-top:8px">هر قیمت فقط یک‌بار (اولین باری که دیده شد) ذخیره می‌شود؛ تغییر قیمت یعنی ردیف جدید.</p></div>`;
    bindRange(render); $('#hxf-ws').onclick = e => { const k = e.target.dataset.w; if (k) { S.worldSrc = k; S.page = 0; render(); } };
    $('#hxf-xl').onclick = async () => { try { download(xlsx([await worldSheet(r)]), `bazarban-world_${stamp()}.xlsx`); } catch (e) { toast(e.message, 1); } };
    try {
      const j = await api('/world', { from: r.from, to: r.to, src: S.worldSrc, order: 'desc', limit: 5000 }), draw = () => {
        const q = S.q.trim().toLowerCase(), R = j.rows.filter(x => !q || (x.name + x.market + x.src).toLowerCase().includes(q)), off = S.page * size;
        $('#hxf-tbl').innerHTML = R.length ? `<div class="hxf-tbl"><table><thead><tr><th class="t">کالا</th><th>بازار</th><th>تاریخ قیمت</th><th>کمترین</th><th>بیشترین</th><th>واحد</th><th>اولین ثبت</th></tr></thead><tbody>${R.slice(off, off + size).map(x => `<tr><td class="t">${esc(x.name)}</td><td>${esc(x.market)}</td><td class="hxf-num">${fa(x.date)}</td><td class="hxf-num hxf-lo">${fmt(x.vmin, 'brent')}</td><td class="hxf-num hxf-hi">${fmt(x.vmax, 'brent')}</td><td class="hxf-ltr">${esc(x.unit)}</td><td class="hxf-num">${fa(jDate(x.seen))} ${fa(jTime(x.seen).slice(0, 5))}</td></tr>`).join('')}</tbody></table></div>${pager(R.length, size)}` : '<div class="hxf-empty">موردی نیست</div>'; bindPager(draw);
      };
      draw(); $('#hxf-wq').oninput = e => { S.q = e.target.value; S.page = 0; draw(); };
    } catch (e) { showErr(e.message); }
  }

  function viewExport() {
    V().innerHTML = `<div class="hxf-panel"><h2>خروجی اکسل کامل</h2><p class="hxf-lbl" style="margin-bottom:10px">همه‌ی نرخ‌ها با مقدار هر منبع، نرخ نهایی، زردچوبه و فلفل و قیمت‌های جهانی؛ هر کدام یک شیت جدا، با تاریخ شمسی و ساعت تهران.</p>${rangeBar('')}<div class="hxf-row"><button class="hxf-btn p" id="hxf-all">ساخت فایل اکسل کامل</button><span id="hxf-expProg" class="hxf-lbl"></span></div></div>`;
    bindRange(render); $('#hxf-all').onclick = exportAll;
  }

  let seq = 0;
  async function render() {
    showErr(''); nav(); const m = S.meta; if (!m) return;
    const view = { rates: viewRates, final: viewFinal, spice: viewSpice, snap: viewSnap, src: viewSrc, world: viewWorld, export: viewExport }[S.tab];
    const mine = ++seq; used = []; reading = true;
    try { await view(); } catch (e) { showErr(e.message); }
    if (mine !== seq) return;
    reading = false;
    const shownFromCache = used; used = [];
    if (!shownFromCache.length) return;
    // تازه‌سازی پشت صحنه؛ فقط اگر پاسخ عوض شده بود دوباره رسم می‌شود
    try {
      const changed = await Promise.all(shownFromCache.map(async ({ k, path, params }) => { const old = cache[k], text = JSON.stringify(await net(path, params)); remember(k, text); return text !== old; }));
      if (mine === seq && changed.includes(true)) { reading = true; await view(); if (mine === seq) reading = false; }
    } catch (e) { if (mine === seq) showErr('نمایش داده‌ی ذخیره‌شده · ' + e.message); }
  }

  async function boot() {
    S.token = getTok();
    if (!S.token) {
      const t = (prompt('توکن ورود به تاریخچه‌ی کامل را وارد کنید:') || '').trim();
      if (!t) { $('#hxf-h2').textContent = 'برای مشاهده‌ی تاریخچه‌ی کامل، توکن لازم است.'; return; }
      setTok(t); S.token = t;
    }
    try {
      used = []; reading = true;
      const m = await api('/meta'); S.meta = m; reading = false;
      if (used.length) net('/meta').then(x => remember(keyOf('/meta', {}), JSON.stringify(x))).catch(e => showErr(e.message));
      used = [];
      const c = m.counts, ago = m.kv.last_ingest ? Math.round((Date.now() - new Date(m.kv.last_ingest)) / 6e4) : null, srcFirst = (m.sources || []).map(x => x.first_ts).sort()[0];
      $('#hxf-h2').innerHTML = `از ${fa(jDate(c.fxagg.a))} تا ${fa(jDate(c.fxagg.b))} · ${fa(c.fxagg.n)} ثبت میانگین ارز، ${fa(c.final.n)} ثبت نرخ نهایی، ${fa(c.spice.n)} ثبت ادویه${srcFirst ? ` · جزئیات هر منبع از ${fa(jDate(srcFirst))} ${fa(jTime(srcFirst).slice(0, 5))}` : ''}`;
      const st = $('#hxf-st'), bad = m.kv.last_error; st.style.setProperty('--c', bad ? 'var(--down,#c8243f)' : ago != null && ago < 30 ? 'var(--up,#087a4f)' : '#9a5b05'); st.innerHTML = `<i class="hxf-dot"></i>${ago == null ? 'در انتظار اولین ثبت' : 'آخرین ثبت ' + fa(ago) + ' دقیقه پیش'}`; if (bad) st.title = bad;
    } catch (e) { showErr(e.message); $('#hxf-h2').textContent = /توکن/.test(e.message) ? 'ورود انجام نشد؛ دوباره تلاش کنید.' : 'اتصال برقرار نشد'; return; }
    render();
  }

  nav(); boot();
  return S;
}
window.Hxf = { mount };
})();
