// واسطه‌ی فقط‌خواندنی برای قیمت‌های عمومی نوبیتکس؛ فقط همین یک آدرس ثابت (پروکسی باز نیست).
const URL_ = "https://apiv2.nobitex.ir/market/stats?srcCurrency=btc,usdt&dstCurrency=rls,usdt";
export default {
  async fetch(req) {
    if (req.method !== "GET") return new Response("GET only", { status: 405 });
    const headers = { "content-type": "application/json; charset=utf-8", "access-control-allow-origin": "*" };
    try {
      const r = await fetch(URL_, { headers: { accept: "application/json" }, cf: { cacheTtlByStatus: { "200-299": 30 }, cacheEverything: true }, signal: AbortSignal.timeout(15000) });
      return new Response(await r.text(), { status: r.status, headers });
    } catch (e) {
      return new Response(JSON.stringify({ error: String(e.message || e) }), { status: 502, headers });
    }
  },
};
