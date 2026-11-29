"""نرخ ارز نهایی بازاربان؛ تنها محل محاسبه در پایتون (آینه‌ی آن در index.html بین دو نشان FXCALC است).

نرخ نهایی = (میانگین نهایی دلار + میانگین نهایی تتر) ÷ ۲. هر میانگین = میانگین حسابی منابع مستقیم روشن
+ خروجی روش درهم + خروجی روش بیت‌کوین (هرکدام فقط یک بار). قیمت خام درهم/بیت‌کوین مستقیم وارد نمی‌شود.
فقط کتابخانه‌ی استاندارد (news_test.py بدون وابستگی notify را import می‌کند).
"""
from __future__ import annotations

import json
import statistics

DEFAULTS = {
    "usd": True, "usdt": True, "aed": True, "btc": True,
    "aed_in_usd": True, "aed_in_usdt": True, "btc_in_usd": True, "btc_in_usdt": True,
    "show_site": True, "show_bot": True, "use_final": True, "aed_factor": 3.6725,
}
LABELS = {
    "usd": "محاسبه و انتشار نرخ دلار", "usdt": "محاسبه و انتشار نرخ تتر",
    "aed": "روش دلار از درهم", "btc": "روش دلار از بیت‌کوین",
    "aed_in_usd": "درهم در میانگین دلار", "aed_in_usdt": "درهم در میانگین تتر",
    "btc_in_usd": "بیت‌کوین در میانگین دلار", "btc_in_usdt": "بیت‌کوین در میانگین تتر",
    "show_site": "جزئیات محاسبات در سایت", "show_bot": "جزئیات محاسبات در گزارش ربات",
    "use_final": "نرخ نهایی در قیمت تمام‌شده",
}
METHODS = {"aed": "دلار تقریبی از درهم", "btc": "دلار تقریبی از بیت‌کوین"}
BTC_USD_TOL = 0.02  # a global BTC quote further than this from the median is dropped


def settings(cfg: dict) -> dict:
    """config.json "fx" merged over the defaults; anything of the wrong type falls back to its default."""
    raw = cfg.get("fx") if isinstance(cfg, dict) else None
    raw = raw if isinstance(raw, dict) else {}
    out = {k: raw[k] if isinstance(raw.get(k), bool) else v for k, v in DEFAULTS.items() if k != "aed_factor"}
    f = raw.get("aed_factor")
    ok = isinstance(f, (int, float)) and not isinstance(f, bool) and 3 <= f <= 4.5
    out["aed_factor"] = f if ok else DEFAULTS["aed_factor"]
    return out


def load_config(path: str = "config.json") -> tuple[dict, bool]:
    """(config, valid). A broken file gives safe defaults instead of stopping the report."""
    try:
        cfg = json.load(open(path, encoding="utf-8"))
        if isinstance(cfg, dict) and isinstance(cfg.get("products"), dict) and isinstance(cfg.get("off", []), list):
            return cfg, True
    except (OSError, ValueError):
        pass
    return {"products": {}, "off": []}, False


def _mean(v: list[float]) -> float | None:
    return statistics.mean(v) if v else None


def compute(fx: dict | None, cfg: dict) -> dict:
    """fx = data["fx"]. Full precision; round only when displaying."""
    s, off = settings(cfg), set(cfg.get("off") or [])
    fx = fx or {}

    def live(group: str, rows) -> list[float]:
        seen: dict[str, float] = {}
        for x in rows or []:  # one value per source id: never count a source twice
            if f"fx|{group}|{x['s']}" not in off and x["v"] > 0:
                seen.setdefault(x["s"], x["v"])
        return list(seen.values())

    items = {i["id"]: i.get("sources") for i in fx.get("items", [])}
    aed = live("aed", items.get("aed")) if s["aed"] else []
    aed_avg = _mean(aed)
    out = {"aed": {"avg": aed_avg, "n": len(aed), "factor": s["aed_factor"],
                   "value": aed_avg * s["aed_factor"] if aed_avg else None}}
    btc = fx.get("btc") or {}
    irt = live("btc_irt", btc.get("toman")) if s["btc"] else []
    usd = live("btc_usd", btc.get("usd")) if s["btc"] else []
    if usd:
        med = statistics.median(usd)
        usd = [p for p in usd if abs(p / med - 1) <= BTC_USD_TOL]
    ia, ua = _mean(irt), _mean(usd)
    out["btc"] = {"irt_avg": ia, "usd_avg": ua, "n_irt": len(irt), "n_usd": len(usd),
                  "value": ia / ua if ia and ua else None}
    for cur in ("usd", "usdt"):
        direct = live(cur, items.get(cur)) if s[cur] else []
        extra = {m: out[m]["value"] for m in METHODS if s[cur] and s[f"{m}_in_{cur}"] and out[m]["value"]}
        vals = direct + list(extra.values())
        out[cur] = {"on": s[cur], "direct_avg": _mean(direct), "direct_n": len(direct), "extra": extra,
                    "avg": _mean(vals), "n": len(vals)}
    # if one side is off or has no source, the other one is the rate (reported through the counts)
    out["rate"] = _mean([out[c]["avg"] for c in ("usd", "usdt") if out[c]["avg"]])
    return out


def effective(data: dict, cfg: dict) -> tuple[float, bool]:
    """(toman per dollar for every cost calculation, True if it is the final Bazarban rate)."""
    if settings(cfg)["use_final"]:
        rate = compute(data.get("fx"), cfg)["rate"]
        if rate:
            return rate, True
    return data.get("usd_toman") or 0, False
