"""Tests for the two dollar estimates (AED x 3.6725 and BTC toman / BTC dollars)."""
from fx_prices import aggregate
import fx_prices

aed = {"id": "aed", **aggregate([("a", 80000), ("b", 80200)])}
ua = fx_prices.usd_from_aed(aed)
assert ua["id"] == "usd_aed" and ua["avg"] == round(80100 * 3.6725) and ua["n"] == 2 and fx_prices.usd_from_aed(None) is None
# 120000 is dropped as a bad global quote; the second exchange quotes rial (/10)
ub = fx_prices.usd_from_btc([("x", 29_400_000_000), ("y", 294_000_000_000)], [100000, 100100, 99900, 120000], 294000)
assert ub["id"] == "usd_btc" and ub["n"] == 2 and ub["avg"] == 294000, ub
assert fx_prices.usd_from_btc([("x", 5)], [100000], 294000) is None and fx_prices.usd_from_btc([], [100000], 294000) is None
assert fx_prices._btc_nobitex({"stats": {"btc-rls": {"latest": "29400000000"}}}) == 29400000000
assert fx_prices._btc_exir({"btc-irt": {"last": 2940000000}}) == 2940000000
assert fx_prices._btc_bitpin([{"symbol": "BTC_IRT", "price": "2940000000"}]) == 2940000000
print("ok")
