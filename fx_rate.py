"""نرخ ارز نهایی بازاربان؛ تنها محل محاسبه در پایتون (آینه‌ی آن در index.html و app/index.html است).

نرخ نهایی = میانگین ساده‌ی ۴ برآورد: دلار مستقیم، تتر مستقیم، دلار از درهم، دلار از بیت‌کوین.
برآوردی که بیش از ۵٪ از میانه‌ی چهار تا فاصله دارد از میانگین کنار گذاشته می‌شود (out["dropped"]).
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
METHODS = {"aed": "دلار تقریبی از درهم", "btc": "دلار تقریبی از بیت‌کوین"}
OUTLIER = 0.05  # an estimate further than this from the median of the four is left out of the final rate
SPREAD_WARN = 0.03  # shortcut: one fixed limit (usual dollar/tether gap is ~0.6%), tune if the warning is noisy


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


def trim(v: list[float]) -> list[float]:
    """Drop quotes further than OUTLIER from the group's median (same rule as fx_prices.aggregate)."""
    if len(v) < 2:
        return v
    med = statistics.median(v)
    return [x for x in v if abs(x / med - 1) <= OUTLIER] or v


def compute(fx: dict | None, cfg: dict) -> dict:
    """fx = data["fx"]. Full precision; round only when displaying."""
    s, off = settings(cfg), set(cfg.get("off") or [])
    fx = fx or {}

    def live(group: str, rows) -> list[float]:
        seen: dict[str, float] = {}
        for x in rows or []:  # one value per source id: never count a source twice
            if f"fx|{group}|{x['s']}" not in off and x["v"] > 0:
                seen.setdefault(x["s"], x["v"])
        return trim(list(seen.values()))

    items = {i["id"]: i.get("sources") for i in fx.get("items", [])}
    aed = live("aed", items.get("aed")) if s["aed"] else []
    aed_avg = _mean(aed)
    out = {"aed": {"avg": aed_avg, "n": len(aed), "factor": s["aed_factor"],
                   "value": aed_avg * s["aed_factor"] if aed_avg else None}}
    btc = fx.get("btc") or {}
    irt = live("btc_irt", btc.get("toman")) if s["btc"] else []
    usd = live("btc_usd", btc.get("usd")) if s["btc"] else []
    ia, ua = _mean(irt), _mean(usd)
    out["btc"] = {"irt_avg": ia, "usd_avg": ua, "n_irt": len(irt), "n_usd": len(usd),
                  "value": ia / ua if ia and ua else None}
    for cur in ("usd", "usdt"):
        direct = live(cur, items.get(cur)) if s[cur] else []
        extra = {m: out[m]["value"] for m in METHODS if s[cur] and s[f"{m}_in_{cur}"] and out[m]["value"]}
        vals = direct + list(extra.values())
        out[cur] = {"on": s[cur], "direct_avg": _mean(direct), "direct_n": len(direct), "extra": extra,
                    "avg": _mean(vals), "n": len(vals)}
    # the independent estimates (direct dollar, direct tether, dirham, bitcoin) should roughly agree
    est = [v for v in (out["usd"]["direct_avg"], out["usdt"]["direct_avg"], out["aed"]["value"], out["btc"]["value"]) if v]
    out["spread"] = max(est) / min(est) - 1 if len(est) > 1 else None
    # final rate = plain mean of the four estimates, minus any that sits more than OUTLIER from their median
    out["est"] = dict(zip(("usd", "usdt", "aed", "btc"),
                          (out["usd"]["direct_avg"], out["usdt"]["direct_avg"], out["aed"]["value"], out["btc"]["value"])))
    live_est = {k: v for k, v in out["est"].items() if v}
    med = statistics.median(live_est.values()) if live_est else None
    out["dropped"] = [k for k, v in live_est.items() if abs(v / med - 1) > OUTLIER]
    kept = [v for k, v in live_est.items() if k not in out["dropped"]]
    if not kept:  # only possible with two far-apart values: better a mean of both than no rate
        kept, out["dropped"] = list(live_est.values()), []
    out["rate"] = _mean(kept)
    return out


def effective(data: dict, cfg: dict) -> tuple[float, bool]:
    """(toman per dollar for every cost calculation, True if it is the final Bazarban rate)."""
    if settings(cfg)["use_final"]:
        rate = compute(data.get("fx"), cfg)["rate"]
        if rate:
            return rate, True
    return data.get("usd_toman") or 0, False
