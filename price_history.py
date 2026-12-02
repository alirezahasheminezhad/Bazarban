"""Durable price archive: one record per Tehran day per metric (open/close/low/high/sum/count)
plus hourly samples for the last 7 days. The site and the app turn the days into Jalali dates.
Per day it also keeps every source's own open/close/low/high/mean ("src"), so the UI can show each source's floor and ceiling.
Run after fetch_prices.py / fx_prices.py; reads data.json, updates price_history.json."""
import json
import sys
from datetime import datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

TEHRAN = ZoneInfo("Asia/Tehran")
DATA, OUT, FXH = Path("data.json"), Path("price_history.json"), Path("fx_history.json")
HOURS_KEPT = 7 * 24
FX_IDS = ("usd", "usdt", "gold", "coin", "aed", "afn", "pkr", "brent")


def parse(t: str) -> datetime:
    return datetime.fromisoformat(t.replace("Z", "+00:00"))


def mean(v: list) -> float | None:
    return sum(v) / len(v) if v else None


def sources(data: dict) -> dict:
    """Metric id -> {source name: price} for this run."""
    out = {}
    for it in (data.get("fx") or {}).get("items", []):
        if it.get("id") in FX_IDS:
            out[it["id"]] = {x["s"]: x["v"] for x in it.get("sources", []) if (x.get("v") or 0) > 0}
    btc = (data.get("fx") or {}).get("btc") or {}
    for key, metric in (("toman", "btc_irt"), ("usd", "btc_usd")):
        out[metric] = {x["s"]: x["v"] for x in btc.get(key, []) if (x.get("v") or 0) > 0}
    return {m: v for m, v in out.items() if v}


def sample(data: dict) -> dict:
    """Metric id -> value for this run (missing metrics are simply left out)."""
    s = {}
    h = (data.get("history") or [{}])[-1]
    for key, metric in (("r", "rate"), ("p", "turmeric"), ("b", "pepper")):
        if (h.get(key) or 0) > 0:
            s[metric] = round(h[key], 4)
    for it in (data.get("fx") or {}).get("items", []):
        if it.get("id") in FX_IDS and (it.get("avg") or 0) > 0:
            s[it["id"]] = it["avg"]
    for m, v in sources(data).items():
        if m.startswith("btc_"):
            s[m] = round(mean(list(v.values())), 4)
    return s


def bump(box: dict, key: str, v: float) -> None:
    r = box.get(key)
    if r is None:
        box[key] = {"o": v, "c": v, "lo": v, "hi": v, "s": v, "n": 1}
    else:
        r["c"], r["lo"], r["hi"] = v, min(r["lo"], v), max(r["hi"], v)
        r["s"], r["n"] = round(r["s"] + v, 4), r["n"] + 1


def add(hist: dict, t: datetime, s: dict, srcs: dict | None = None) -> None:
    loc = t.astimezone(TEHRAN)
    day = hist["days"].setdefault(loc.strftime("%Y-%m-%d"), {})
    for m, v in s.items():
        bump(day, m, v)
    # shortcut: per-source detail makes the file ~1.5 MB/year; split it by month when it passes a few MB
    for m, per in (srcs or {}).items():
        for name, v in per.items():
            bump(day.setdefault("src", {}).setdefault(m, {}), name, v)
    hist["hours"].setdefault(loc.strftime("%Y-%m-%dT%H"), {}).update(s)  # last sample of the hour wins
    hist["last_t"] = t.isoformat()


def backfill(hist: dict, until: datetime) -> None:
    """First run only: rebuild rate/usd/usdt days from the 30-day fx_history.json (older than this run)."""
    if not FXH.exists():
        return
    for row in json.loads(FXH.read_text(encoding="utf-8")):
        if parse(row["t"]) >= until:
            continue
        s = {"rate": row.get("used"), "usd": (row.get("usd") or {}).get("avg"), "usdt": (row.get("usdt") or {}).get("avg")}
        add(hist, parse(row["t"]), {k: v for k, v in s.items() if v and v > 0})


def update(hist: dict, data: dict) -> bool:
    t = parse(data["updated"])
    if hist.get("last_t") and t <= parse(hist["last_t"]):
        return False  # same run seen twice
    add(hist, t, sample(data), sources(data))
    for k in sorted(hist["hours"])[:-HOURS_KEPT]:
        del hist["hours"][k]
    return True


def main() -> None:
    data = json.loads(DATA.read_text(encoding="utf-8"))
    if OUT.exists():
        hist = json.loads(OUT.read_text(encoding="utf-8"))
    else:
        hist = {"v": 1, "last_t": "", "days": {}, "hours": {}}
        backfill(hist, parse(data["updated"]))
    update(hist, data)
    OUT.write_text(json.dumps(hist, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"price history: {len(hist['days'])} days, {len(hist['hours'])} hours")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as e:  # a broken archive must never stop the price update
        print(f"price history: {type(e).__name__}: {e}", file=sys.stderr)
        sys.exit(1)
