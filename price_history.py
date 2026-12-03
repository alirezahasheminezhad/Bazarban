"""Durable price archive: one record per Tehran day per metric (open/close/low/high/sum/count)
plus hourly samples for the last 7 days. The site and the app turn the days into Jalali dates.
Per day it also keeps every source's own open/close/low/high/mean ("src"), so the UI can show each source's floor and ceiling.
Run after fetch_prices.py / fx_prices.py; reads data.json, updates price_history.json."""
import json
import sys

import fx_rate
from datetime import datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

TEHRAN = ZoneInfo("Asia/Tehran")
DATA, OUT, FXH = Path("data.json"), Path("price_history.json"), Path("fx_history.json")
MAX_BYTES = 30 * 1024 * 1024  # history is kept forever; only if the file passes this, the oldest days are dropped (GitHub's hard file limit is 100 MB)
HOURS_KEPT = 7 * 24
HOURS_SRC_KEPT = 3 * 24  # per-source hourly detail is the bulky part, so it is kept for 3 days
WORLD = {"spices_board": ("Spices Board هند", "دلار / تن"), "arm_pk": ("ARM پاکستان", "روپیه پاکستان / کیلو"),
         "govi": ("Govi Saviya سری‌لانکا", "روپیه سریلانکا / کیلو")}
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


def world(data: dict) -> dict:
    """World spice rows as metrics "w|<source>|<item id>" (same id the site's off-switches use) -> value, floor, ceiling, label."""
    out = {}
    for key, (group, unit) in WORLD.items():
        for i in (data.get("world") or {}).get(key, {}).get("items", []) or []:
            v = i.get("usd_ton") if i.get("usd_ton") is not None else i.get("lkr_kg")
            lo, hi = i.get("min"), i.get("max")
            if v is None and i.get("kg_min") is not None:
                lo, hi = i["kg_min"], i["kg_max"]
                v = (lo + hi) / 2
            if not v or v <= 0:
                continue
            ident = " · ".join(str(i[f]) for f in ("source", "name", "spice", "commodity", "market", "grade") if i.get(f))
            title = " · ".join(str(i[f]) for f in ("spice", "commodity", "market_fa", "grade_fa") if i.get(f)) or ident
            out[f"w|{key}|{ident}"] = {"v": v, "lo": lo if lo else v, "hi": hi if hi else v, "t": title, "g": group, "u": unit}
    return out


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
    for m, w in world(data).items():
        s[m] = w["v"]
    res = fx_rate.compute(data.get("fx"), fx_rate.load_config()[0])
    four = {"est_usd": res["usd"]["direct_avg"], "est_usdt": res["usdt"]["direct_avg"], "est_aed": res["aed"]["value"], "est_btc": res["btc"]["value"]}
    four = {k: round(v, 2) for k, v in four.items() if v}
    s.update(four)
    if four:
        s["est_avg"] = round(mean(list(four.values())), 2)  # the plain mean of the four dollar estimates
    return s


def bump(box: dict, key: str, v: float, lo: float | None = None, hi: float | None = None) -> None:
    lo, hi = (v if lo is None else lo), (v if hi is None else hi)
    r = box.get(key)
    if r is None:
        box[key] = {"o": v, "c": v, "lo": lo, "hi": hi, "s": v, "n": 1}
    else:
        r["c"], r["lo"], r["hi"] = v, min(r["lo"], lo), max(r["hi"], hi)
        r["s"], r["n"] = round(r["s"] + v, 4), r["n"] + 1


def bump_hour(box: dict, v: float, mm: int) -> None:
    """[first, floor, ceiling, last, sum, count, [[minute, value], ...]] for one source inside one hour."""
    if not box:
        box.extend([v, v, v, v, v, 1, [[mm, v]]])
    else:
        box[1], box[2], box[3], box[4], box[5] = min(box[1], v), max(box[2], v), v, round(box[4] + v, 4), box[5] + 1
        if len(box) < 7:
            box.append([])  # archive written before run minutes were kept
        box[6].append([mm, v])


def add(hist: dict, t: datetime, s: dict, srcs: dict | None = None, wd: dict | None = None) -> None:
    loc = t.astimezone(TEHRAN)
    day = hist["days"].setdefault(loc.strftime("%Y-%m-%d"), {})
    for m, v in s.items():
        w = (wd or {}).get(m)
        bump(day, m, v, w["lo"] if w else None, w["hi"] if w else None)
        if w:
            hist.setdefault("meta", {})[m] = {"t": w["t"], "g": w["g"], "u": w["u"]}
    # shortcut: per-source detail makes the file ~1.5 MB/year; split it by month when it passes a few MB
    for m, per in (srcs or {}).items():
        for name, v in per.items():
            bump(day.setdefault("src", {}).setdefault(m, {}), name, v)
    hour = hist["hours"].setdefault(loc.strftime("%Y-%m-%dT%H"), {})
    hour.update(s)  # last sample of the hour wins
    for m, v in s.items():  # every run's own value and minute (when the inquiry was made)
        hour.setdefault("_p", {}).setdefault(m, []).append([loc.minute, v])
    for m, per in (srcs or {}).items():
        for name, v in per.items():
            bump_hour(hour.setdefault("_s", {}).setdefault(m, {}).setdefault(name, []), v, loc.minute)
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
    add(hist, t, sample(data), sources(data), world(data))
    for k in sorted(hist["hours"])[:-HOURS_KEPT]:
        del hist["hours"][k]
    for k in sorted(hist["hours"])[:-HOURS_SRC_KEPT]:
        hist["hours"][k].pop("_s", None)
        hist["hours"][k].pop("_p", None)
    return True


def dump(hist: dict, limit: int = MAX_BYTES) -> str:
    """Serialise; if over the limit, drop the oldest days (in batches) until it fits."""
    raw = json.dumps(hist, ensure_ascii=False, separators=(",", ":"))
    while len(raw.encode()) > limit and len(hist["days"]) > 1:
        per_day = len(raw.encode()) / len(hist["days"])
        drop = max(1, min(len(hist["days"]) - 1, int((len(raw.encode()) - limit) / per_day) + 1))
        for k in sorted(hist["days"])[:drop]:
            del hist["days"][k]
        raw = json.dumps(hist, ensure_ascii=False, separators=(",", ":"))
    return raw


def main() -> None:
    data = json.loads(DATA.read_text(encoding="utf-8"))
    if OUT.exists():
        hist = json.loads(OUT.read_text(encoding="utf-8"))
    else:
        hist = {"v": 1, "last_t": "", "days": {}, "hours": {}}
        backfill(hist, parse(data["updated"]))
    update(hist, data)
    OUT.write_text(dump(hist), encoding="utf-8")
    print(f"price history: {len(hist['days'])} days, {len(hist['hours'])} hours")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as e:  # a broken archive must never stop the price update
        print(f"price history: {type(e).__name__}: {e}", file=sys.stderr)
        sys.exit(1)
