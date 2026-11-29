"""Tests for the unified exchange rate (fx_rate), the bot report and history."""
import json
import os
import tempfile

import fx_prices
import fx_rate
import notify


def src(*pairs):
    return [{"s": s, "v": v, "ok": True} for s, v in pairs]


def item(i, *pairs):
    return {**fx_prices.aggregate(list(pairs)), "id": i, "name": i}


FX = {"updated": "2026-11-29T05:00:00Z",
      "items": [item("usd", ("a", 290000), ("b", 292000)), item("usdt", ("c", 294000), ("d", 296000), ("e", 298000)),
                item("aed", *[(f"d{n}", 81500) for n in range(8)])],
      "btc": {"toman": src(("x", 3_000_000_000), ("y", 3_000_000_000)), "usd": src(("g", 100000), ("h", 100000), ("bad", 120000))}}
CFG = {"products": {}, "off": []}

# 1, 2: the two methods
r = fx_rate.compute(FX, CFG)
assert r["aed"]["value"] == 299308.75 and r["btc"]["value"] == 30000 and r["btc"]["n_usd"] == 2
# 3, 4, 8: one value per method, plain arithmetic means, final = mean of the two averages
assert r["usd"]["n"] == 4 and r["usdt"]["n"] == 5
assert r["usd"]["avg"] == (290000 + 292000 + 299308.75 + 30000) / 4
assert r["usdt"]["avg"] == (294000 + 296000 + 298000 + 299308.75 + 30000) / 5
assert r["rate"] == (r["usd"]["avg"] + r["usdt"]["avg"]) / 2
# duplicate source id counts once
dup = {"items": [{"id": "usd", "sources": src(("a", 100), ("a", 900))}]}
assert fx_rate.compute(dup, CFG)["usd"]["avg"] == 100
# 5: method off; separate participation per average; display switches don't change the numbers
off = fx_rate.compute(FX, {**CFG, "fx": {"aed": False}})
assert off["aed"]["value"] is None and "aed" not in off["usd"]["extra"] and "aed" not in off["usdt"]["extra"]
one = fx_rate.compute(FX, {**CFG, "fx": {"aed_in_usdt": False}})
assert "aed" in one["usd"]["extra"] and "aed" not in one["usdt"]["extra"]
assert fx_rate.compute(FX, {**CFG, "fx": {"show_bot": False, "show_site": False}}) == r
# 6: a source switched off leaves its average; BTC and AED sources too
assert fx_rate.compute(FX, {"off": ["fx|usd|a"]})["usd"]["direct_avg"] == 292000
assert fx_rate.compute(FX, {"off": ["fx|btc_irt|x", "fx|btc_irt|y"]})["btc"]["value"] is None
# nothing valid -> no rate, fall back to the ArzDigital dollar
assert fx_rate.compute({}, CFG)["rate"] is None and fx_rate.effective({"usd_toman": 5}, CFG) == (5, False)
assert fx_rate.compute(FX, {"fx": {"usd": False}})["rate"] == fx_rate.compute(FX, CFG)["usdt"]["avg"]
# bad settings -> defaults
assert fx_rate.settings({"fx": {"usd": "no", "aed_factor": -1}}) == fx_rate.DEFAULTS
assert fx_rate.settings({"fx": 7}) == fx_rate.DEFAULTS

# 9: product cost and history use the final rate
data = {"usd_toman": 1000, "usd_per_ton": 1000, "fx": FX, "history": [{"t": "2026-11-29T05:00:00Z", "r": 1000}]}
product = {"name": "p", "tons": 1, "cnt": 1, "oon": 0, "opct": 0, "ofix": 0, "costs": []}
cfg = {"products": {"t": product}, "off": []}
assert f"مبلغ کل: {notify.fa(r['rate'] * 1000)} تومان" in notify.build_message(data, cfg)
assert f"مبلغ کل: {notify.fa(1000 * 1000)} تومان" in notify.build_message(data, {**cfg, "fx": {"use_final": False}})
rows = fx_prices.record(data, cfg, [{"t": "2000-01-01T00:00:00Z"}])
assert data["history"][-1] == {"t": "2026-11-29T05:00:00Z", "r": r["rate"], "ra": 1000}
assert len(rows) == 1 and rows[0]["rate"] == r["rate"] and rows[0]["settings"]["aed_factor"] == 3.6725

# bot report: estimates appear in both lists, details only when switched on
msg = notify.plain(notify.build_fx_message(data, cfg))
assert msg.count("🧮 دلار تقریبی از درهم: ") == 2 and "نرخ نهایی بازاربان" in msg and "میانگین درهم" in msg
assert "میانگین درهم" not in notify.build_fx_message(data, {**cfg, "fx": {"show_bot": False}})
assert "میانگین نهایی تتر" not in notify.build_fx_message(data, {**cfg, "fx": {"usdt": False}})

# 7, 10: settings saved by the site in config.json are what the bot reads after a restart
c = {"products": {}, "off": ["fx|usd|a"], "fx": {"aed": False}}
path = os.path.join(tempfile.mkdtemp(), "config.json")
open(path, "w", encoding="utf-8").write(json.dumps(c))
loaded, ok = fx_rate.load_config(path)
assert ok and fx_rate.compute(FX, loaded)["usd"]["direct_avg"] == 292000 and fx_rate.settings(loaded)["aed"] is False
open(path, "w").write("{broken")
assert fx_rate.load_config(path) == ({"products": {}, "off": []}, False)

# raw BTC quotes: a rial feed is /10, an unrealistic quote is dropped
raw = fx_prices.btc_raw([("x", 29_400_000_000), ("y", 294_000_000_000), ("z", 5)], [("g", 100000)], 294000)
assert [q["v"] for q in raw["toman"]] == [29_400_000_000] * 2
assert fx_prices._btc_nobitex({"stats": {"btc-rls": {"latest": "29400000000"}}}) == 29400000000
assert fx_prices._btc_exir({"btc-irt": {"last": 2940000000}}) == 2940000000
assert fx_prices._btc_bitpin([{"symbol": "BTC_IRT", "price": "2940000000"}]) == 2940000000
print("ok")
# owner's layout: dollar, tether, the two calculations, then the other currencies; each average after its sources
m = notify.plain(notify.build_fx_message(data, cfg))
order = [m.index(x) for x in ("💵 usd", "🪙 usdt", "🧮 دلار تقریبی از درهم\n", "🧮 دلار تقریبی از بیت‌کوین\n")]
assert order == sorted(order) and "🇦🇪 aed" not in m and "🇦🇪 aed" in notify.plain(notify.build_fx_message(data, {**cfg, "fx": {"show_bot": False}}))
assert m.index("• a:") < m.index("میانگین منابع مستقیم") < m.index("میانگین نهایی (")
print("layout ok")

# Telegram HTML: quote block, final rate first, escaped names, balanced tags in every chunk, plain text for Rubika
import re
from unittest import mock
many = {**data, "fx": {**FX, "items": FX["items"] + [{**item("gold", *[(f"s<{n}>&" + "x" * 40, 1000) for n in range(150)]), "name": "g"}]}}
h = notify.build_fx_message(many, cfg)
assert h.index("<blockquote>⭐") < h.index("میانگین نهایی دلار") and "s&lt;0&gt;&amp;" in h and "• a: <code>" in h
parts = notify.chunks(h)
assert len(parts) > 1
for part in parts:
    assert len(part) <= 4096
    assert all(part.count(f"<{tag}>") == part.count(f"</{tag}>") for tag in ("b", "code", "blockquote")), part[:200]
assert "<" not in re.sub(r"s<\d+>", "", notify.plain(h))
env = {"TELEGRAM_BOT_TOKEN": "t", "TELEGRAM_CHAT_ID": "1", "RUBIKA_BOT_TOKEN": "r", "RUBIKA_CHAT_ID": "2"}
with mock.patch.dict(os.environ, env), mock.patch.object(notify.requests, "post") as post:
    post.return_value.json.return_value = {"status": "OK"}
    notify.send("<b>x</b>", html=True)
    tg, rb = (c.kwargs["json"] for c in post.call_args_list)
    assert tg["parse_mode"] == "HTML" and "<b>x</b>" in tg["text"] and rb["text"] == "\u200fx" and "parse_mode" not in rb
print("html ok")
