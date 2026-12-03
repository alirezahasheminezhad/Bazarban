"""Self-check for price_history.py: python test_price_history.py"""
from datetime import datetime, timezone

import price_history as ph

D1 = {"updated": "2026-12-02T10:00:00Z", "history": [{"r": 300000, "p": 2500, "b": 8000}],
      "fx": {"items": [{"id": "usd", "avg": 298000, "sources": [{"s": "a", "v": 297000}, {"s": "b", "v": 299000}]},
                       {"id": "gold", "avg": 26000000}, {"id": "x", "avg": 5}],
             "btc": {"toman": [{"s": "n", "v": 17e9}, {"s": "m", "v": 19e9}], "usd": [{"s": "k", "v": 58000}]}},
      "world": {"arm_pk": {"items": [{"commodity": "فلفل", "market": "R", "market_fa": "راولپندی", "kg_min": 350, "kg_max": 575}]}}}
D2 = {**D1, "updated": "2026-12-02T11:00:00Z", "history": [{"r": 302000, "p": 2600, "b": 8000}],
      "fx": {"items": [{"id": "usd", "avg": 300000, "sources": [{"s": "a", "v": 301000}, {"s": "b", "v": 299500}]}]}}
D3 = {**D1, "updated": "2026-12-02T21:00:00Z"}  # 00:30 Tehran next day

h = {"v": 1, "last_t": "", "days": {}, "hours": {}}
assert ph.update(h, D1) and ph.update(h, D2)
assert not ph.update(h, D2), "same run twice must be ignored"
d = h["days"]["2026-12-02"]
assert d["rate"] == {"o": 300000, "c": 302000, "lo": 300000, "hi": 302000, "s": 602000, "n": 2}
assert d["usd"]["s"] / d["usd"]["n"] == 299000 and "x" not in d
assert d["gold"]["n"] == 1, "a metric missing in a run is not counted"
src = d["src"]["usd"]
assert src["a"] == {"o": 297000, "c": 301000, "lo": 297000, "hi": 301000, "s": 598000, "n": 2}, "per-source floor/ceiling"
assert src["b"]["lo"] == 299000 and src["b"]["hi"] == 299500
assert d["btc_irt"]["o"] == 18e9 and d["src"]["btc_irt"]["m"]["hi"] == 19e9 and "gold" not in d["src"]
wid = "w|arm_pk|فلفل · R"
assert d[wid]["lo"] == 350 and d[wid]["hi"] == 575 and h["meta"][wid]["g"] == "ARM پاکستان", "world item floor/ceiling"
hr = h["hours"]["2026-12-02T13"]  # 10:00Z = 13:30 Tehran
assert hr["_s"]["usd"]["a"] == [297000, 297000, 297000, 297000, 297000, 1, [[30, 297000]]]
assert h["hours"]["2026-12-02T14"]["_s"]["usd"]["b"] == [299500] * 5 + [1, [[30, 299500]]]
assert ph.update(h, D3) and "2026-12-03" in h["days"], "Tehran midnight starts a new day"
h = {"v": 1, "last_t": "", "days": {}, "hours": {}}
for i in range(ph.HOURS_KEPT + 5):
    ph.update(h, {**D1, "updated": datetime.fromtimestamp(1796000000 + 3600 * i, timezone.utc).isoformat()})
assert len(h["hours"]) == ph.HOURS_KEPT
assert sum("_s" in v for v in h["hours"].values()) == ph.HOURS_SRC_KEPT, "per-source hourly detail is pruned sooner"
big = {"v": 1, "last_t": "", "days": {f"2026-01-{i:02d}": {"usd": {"o": 1, "c": 1, "lo": 1, "hi": 1, "s": 1, "n": 1}} for i in range(1, 29)}, "hours": {}}
raw = ph.dump(big, limit=600)
assert len(raw.encode()) <= 600 and "2026-01-28" in big["days"] and "2026-01-01" not in big["days"], "oldest days go first"
assert len(ph.dump(big, limit=10)) and len(big["days"]) == 1, "never empties the archive"
small = {"v": 1, "last_t": "", "days": {"2026-01-01": {}, "2026-01-02": {}}, "hours": {}}
ph.dump(small); assert len(small["days"]) == 2, "under the limit nothing is deleted"
assert hr["_p"]["usd"] == [[30, 298000]] and "est_avg" in d and d["est_avg"]["n"] == 2, "run minutes + mean of the four dollars"
old = {"v": 1, "last_t": "", "days": {}, "hours": {"2026-12-02T13": {"_s": {"usd": {"a": [1, 1, 1, 1, 1, 1]}}}}}
assert ph.update(old, D1) and old["hours"]["2026-12-02T13"]["_s"]["usd"]["a"][6] == [[30, 297000]], "old 6-field archive still works"
print("price history ok")
