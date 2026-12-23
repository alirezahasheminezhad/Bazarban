// مسیر دوم دریافت قیمت برای اپ اندروید: فقط همین سه فایل عمومی ریپو را از GitHub برمی‌گرداند (بدون رمز و توکن).
const RAW = "https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/";
const FILES = new Set(["data/data.json", "data/price_history.json", "main/config.json"]);
const CORS = { "access-control-allow-origin": "*" };

export default {
  async fetch(req) {
    const path = new URL(req.url).pathname.slice(1);
    if (req.method !== "GET" || !FILES.has(path)) return new Response("not found", { status: 404, headers: CORS });
    const r = await fetch(RAW + path, { cf: { cacheTtl: 30 } });
    if (!r.ok) return new Response("upstream error", { status: 502, headers: CORS });
    const etag = r.headers.get("etag");
    const headers = { ...CORS, "content-type": "application/json; charset=utf-8", "cache-control": "no-cache", ...(etag && { etag }) };
    // Cloudflare ممکن است ETag را به شکل ضعیف (W/) برگرداند
    const same = etag && (req.headers.get("if-none-match") || "").replace(/^W\//, "") === etag.replace(/^W\//, "");
    return same ? new Response(null, { status: 304, headers }) : new Response(r.body, { headers });
  },
};
