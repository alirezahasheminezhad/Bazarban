"""Self-check for price_history.py: python test_price_history.py"""
from datetime import datetime, timezone

import price_history as ph

D1 = {"updated": "2026-12-02T10:00:00Z", "history": [{"r": 300000, "p": 2500, "b": 8000}],
      "fx": {"items": [{"id": "usd", "avg": 298000}, {"id": "gold", "avg": 26000000}, {"id": "x", "avg": 5}]}}
D2 = {**D1, "updated": "2026-12-02T11:00:00Z", "history": [{"r": 302000, "p": 2600, "b": 8000}],
      "fx": {"items": [{"id": "usd", "avg": 300000}]}}
D3 = {**D1, "updated": "2026-12-02T21:00:00Z"}  # 00:30 Tehran next day

h = {"v": 1, "last_t": "", "days": {}, "hours": {}}
assert ph.update(h, D1) and ph.update(h, D2)
assert not ph.update(h, D2), "same run twice must be ignored"
d = h["days"]["2026-12-02"]
assert d["rate"] == {"o": 300000, "c": 302000, "lo": 300000, "hi": 302000, "s": 602000, "n": 2}
assert d["usd"]["s"] / d["usd"]["n"] == 299000 and "x" not in d
assert d["gold"]["n"] == 1, "a metric missing in a run is not counted"
assert ph.update(h, D3) and "2026-12-03" in h["days"], "Tehran midnight starts a new day"
h = {"v": 1, "last_t": "", "days": {}, "hours": {}}
for i in range(ph.HOURS_KEPT + 5):
    ph.update(h, {**D1, "updated": datetime.fromtimestamp(1796000000 + 3600 * i, timezone.utc).isoformat()})
assert len(h["hours"]) == ph.HOURS_KEPT
print("price history ok")
