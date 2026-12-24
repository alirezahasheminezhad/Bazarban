#!/usr/bin/env python3
"""Fetch USD, USDT, gold, AFN, PKR, AED (toman) and Brent oil (USD) prices from several sources and add
data["fx"] to data.json: per currency the average of the sources that agree, plus a
confidence % (agreeing sources / all sources). Runs in the same job as fetch_prices.py.
Each source is independent: one that fails or changes layout is just skipped.
"""
from __future__ import annotations

import json
import os
import re
import statistics
import sys
import time
import unicodedata
from concurrent.futures import ThreadPoolExecutor
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

import requests
from bs4 import BeautifulSoup

try:  # Chrome TLS fingerprint: several Iranian exchanges reject plain python-requests (the reference MCPs do the same)
    from curl_cffi import requests as cffi
except ImportError:
    cffi = None

import fx_rate
from fetch_prices import HEADERS, digits_to_ascii, render_html

OUTPUT = Path("data.json")
FX_HISTORY = Path("fx_history.json")
FX_HISTORY_DAYS = 30  # shortcut: one JSON file; move to monthly files or a database for longer comparisons
TOL = 0.05  # a source further than this from the median of its group is shown red and left out of the average
FAIL_ALERT = 8  # consecutive misses (runs are 15 min apart, so ~2 h) of a source that used to work before the group is told
RENDER_BUDGET_S = 180  # total time allowed for slow browser fallbacks

# currency: (name, keyword regex, expected toman given the USD rate, tolerance of that expectation)
SPEC = {
    "usd": ("دلار آمریکا", r"دلار", lambda u: u, 0.06),
    "usdt": ("تتر (USDT)", r"تتر|USDT", lambda u: u, 0.08),
    "gold": ("طلا ۱۸ عیار (هر گرم)", r"طلای?\s*18\s*عیار|گرم\s*طلای?\s*18", None, None),
    "coin": ("سکه امامی (تمام)", r"سکه", lambda u: None, None),
    "afn": ("افغانی افغانستان", r"افغانی", lambda u: u / 70, 0.25),
    "pkr": ("روپیه پاکستان", r"روپیه", lambda u: u / 280, 0.15),
    "aed": ("درهم امارات", r"درهم", lambda u: u / 3.6725, 0.08),
    "brent": ("نفت برنت (هر بشکه)", r"برنت", None, None),
}
USD_UNIT = {"brent": "دلار"}  # priced in dollars with decimals; everything else is whole toman
OK, KIF = "https://ok-ex.io/live/currency/", "https://kifpool.me/live/currency"
BIT, TAB = "https://bitpin.ir/academy/live/currency/", "https://tabdeal.org/convert/"
TGJU, ALAN, ARZ = "https://www.tgju.org/profile/", "https://alanchand.com/currencies-price/", "https://arzdigital.com/"
# (currency, source label, url). The owner's references for PKR/AFN come first; the rest are best guesses
# for the same sites. Wrong or blocked ones just log "none".
PLAN = [
    ("usd", "ok-ex.io", OK), ("usd", "kifpool.me", KIF),
    ("usd", "tgju.org", TGJU + "price_dollar_rl"), ("usd", "alanchand.com", ALAN + "usd"),
    ("usdt", "arzdigital.com", ARZ + "coins/tether/"), ("usdt", "kifpool.me", KIF),
    ("gold", "tgju.org", TGJU + "geram18"), ("gold", "kifpool.me", KIF),
    ("coin", "tgju.org", TGJU + "sekee"),
    ("afn", "tgju.org", TGJU + "price_afn"), ("afn", "bitpin.ir", BIT + "afn/"),
    ("afn", "tabdeal.org", TAB + "afn-irr"), ("afn", "alanchand.com", ALAN + "afn"),
    ("pkr", "tgju.org", TGJU + "price_pkr"), ("pkr", "alanchand.com", ALAN + "pkr"),
    ("pkr", "arzdigital.com", ARZ + "convert/pakistani-rupee/ir-toman/"),
    ("aed", "ok-ex.io", OK), ("aed", "kifpool.me", KIF),
    ("aed", "tgju.org", TGJU + "price_aed"), ("aed", "alanchand.com", ALAN + "aed"),
    # same URL patterns as the owner's AFN/PKR references (guesses; a 404 is just skipped)
    ("usd", "bitpin.ir", BIT + "usd/"), ("aed", "bitpin.ir", BIT + "aed/"), ("pkr", "bitpin.ir", BIT + "pkr/"),
    ("usd", "tabdeal.org", TAB + "usd-irr"), ("aed", "tabdeal.org", TAB + "aed-irr"),
    ("pkr", "tabdeal.org", TAB + "pkr-irr"),
    ("usd", "arzdigital.com", ARZ + "convert/united-states-dollar/ir-toman/"),
    ("afn", "arzdigital.com", ARZ + "convert/afghan-afghani/ir-toman/"),
    ("aed", "arzdigital.com", ARZ + "convert/united-arab-emirates-dirham/ir-toman/"),
    *[(c, "pishkhanak.com", "https://pishkhanak.com/economy") for c in ("usd", "usdt", "gold", "coin", "brent")],
    *[(c, "yekrial.com", "https://yekrial.com/") for c in ("usd", "aed", "afn")],  # no PKR, gold or coin there
    ("brent", "tradingeconomics.com", "https://tradingeconomics.com/commodity/brent-crude-oil"),
    *[(c, "rialxe.com", "https://rialxe.com/currencies/") for c in ("usd", "aed", "afn", "pkr")],
    *[(c, "arzesh.app", "https://arzesh.app/fa/") for c in ("usd", "aed", "gold", "coin")],
]
# Dated pages read by exact row names (toman); two numbers are buy and sell -> their middle.
PAGE_RX = {
    "rialxe.com": {c: name + r" ([\d,]+) ([\d,]+)" for c, name in (
        ("usd", "دلار آمریکا"), ("aed", "درهم امارات"), ("afn", "افغانی افغانستان"), ("pkr", "روپیه پاکستان"))},
    "arzesh.app": {c: name + r" (\d[\d٬,]*)" for c, name in (
        ("usd", "دلار آمریکا(?: USD)?"), ("aed", "درهم امارات"), ("gold", "طلای 18 عیار(?: 18K)?"), ("coin", "سکه امامی"))},
}
J_MONTHS = ("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
SARAFI = "https://sarafi.af/fa"  # only its dollar BTC price: its toman rate (2 digits, per 1000) is ~4% off the market
KEYWORD = {("brent", "tradingeconomics.com"): r"Actual"}  # the page header: "Actual 95.107"
NUM = re.compile(r"\d[\d,٬]*(?:[.٫]\d+)?")


def to_text(html: str) -> str:
    return re.sub(r"\s+", " ", digits_to_ascii(BeautifulSoup(html, "html.parser").get_text(" ", strip=True)))


def find_price(text: str, kw: str, lo: float, hi: float, divisors=(1, 10)) -> float | None:
    """First number after the keyword that lands in [lo, hi] as toman (a rial figure is /10)."""
    for m in re.finditer(kw, text):
        for n in NUM.findall(text[m.end():m.end() + 150]):
            v = float(n.replace(",", "").replace("٬", "").replace("٫", "."))
            for d in divisors:
                if lo <= v / d <= hi:
                    return v / d
    return None


def aggregate(vals: list[tuple[str, float]], tol: float = TOL, digits: int | None = None) -> dict:
    """vals: [(source, price)]; digits=None rounds to whole numbers. Average of the sources within tol of the group's median;
    the others get ok=False (shown red, not averaged). Confidence % = share of sources kept."""
    n = len(vals)
    med = statistics.median(w for _, w in vals)
    ok = [n == 1 or abs(w / med - 1) <= tol for _, w in vals]
    agree = sum(ok)
    if not agree:  # only two far-apart values: better their mean than nothing
        ok, agree = [True] * n, 1  # but they disagree, so confidence is not 100%
    conf = None if n == 1 else round(100 * agree / n)
    return {"avg": round(statistics.mean(w for (_, w), o in zip(vals, ok) if o), digits), "conf": conf, "n": n, "k": sum(ok),
            "sources": [{"s": s, "v": round(w, digits), "ok": o} for (s, w), o in zip(vals, ok)]}


def bounds(cur: str, usd: float):
    _, _, exp, tol = SPEC[cur]
    if cur == "brent":
        return 20, 300  # dollars per barrel
    if cur == "coin":
        return 5e7, 1e10  # a full Emami coin is ~10x a gram of 18k gold plus the market bubble
    return (exp(usd) * (1 - tol), exp(usd) * (1 + tol)) if exp else (1e6, 1e9)  # gold: wide


def jalali(day: date) -> tuple[int, int, int]:
    """Gregorian -> Iranian calendar (year, month, day)."""
    y2 = day.year + (day.month > 2)
    n = (355666 + 365 * day.year + (y2 + 3) // 4 - (y2 + 99) // 100 + (y2 + 399) // 400 + day.day
         + (0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)[day.month - 1])
    y, n = -1595 + 33 * (n // 12053), n % 12053
    y, n = y + 4 * (n // 1461), n % 1461
    if n > 365:
        y, n = y + (n - 1) // 365, (n - 1) % 365
    return (y, 1 + n // 31, 1 + n % 31) if n < 186 else (y, 7 + (n - 186) // 30, 1 + (n - 186) % 30)


def page_price(cur: str, label: str, text: str, usd: float, now: datetime | None = None) -> float | None:
    """A price from a dated page; ignored unless the page's own date is today or yesterday in Tehran."""
    today = ((now or datetime.now(timezone.utc)) + timedelta(hours=3, minutes=30)).date()
    stamp = re.search(rf"(\d{{1,2}}) ({'|'.join(J_MONTHS)}) (1[34]\d\d)", text)
    if not stamp or (int(stamp[3]), J_MONTHS.index(stamp[2]) + 1, int(stamp[1])) not in (jalali(today), jalali(today - timedelta(days=1))):
        return None
    m = re.search(PAGE_RX[label][cur], text)
    if not m:
        return None
    nums = [float(g.replace(",", "").replace("٬", "")) for g in m.groups()]
    v = sum(nums) / len(nums)
    lo, hi = bounds(cur, usd)
    return v if lo <= v <= hi else None


def extract(cur: str, label: str, text: str, usd: float) -> float | None:
    if label in PAGE_RX:
        return page_price(cur, label, text, usd)
    lo, hi = bounds(cur, usd)
    wide = cur in ("gold", "coin", "brent")  # never /10 by guess: the unit is fixed per site
    div = (10,) if wide and label == "tgju.org" else (1,) if wide else (1, 10)
    return find_price(text, KEYWORD.get((cur, label), SPEC[cur][1]), lo, hi, div)


NABZESH = {"usd": "USD", "usdt": "USDT", "afn": "AFN", "pkr": "PKR", "aed": "AED", "gold": "GOLD18_MG", "coin": None}


def fetch_nabzesh(cur: str, usd: float) -> float | None:
    """nabzesh.ir public API (docs: api.nabzesh.ir); the key is optional. GOLD18_MG is per milligram."""
    key = os.environ.get("NABZESH_API_KEY")
    ticker = NABZESH.get(cur)
    if cur not in NABZESH:
        return None
    try:
        if cur == "coin":  # find the Emami coin ticker by its Persian name
            rows = requests.get("https://api.nabzesh.ir/v1/currencies", params={"search": "امامی"}, headers=HEADERS, timeout=20).json()["data"]
            ticker = next((c["ticker"] for c in rows if "امامی" in c["name"]["fa"]
                           and not any(w in c["name"]["fa"] for w in ("نیم", "ربع", "گرمی"))), None)
            if not ticker:
                return None
        r = requests.get(f"https://api.nabzesh.ir/v1/currencies/{ticker}", params={"quote": "IRT"},
                         headers={**HEADERS, **({"x-api-key": key} if key else {})}, timeout=20)
        r.raise_for_status()
        p = r.json()["price"]
        if p.get("isStale"):
            return None
        v = float(p["price"])
    except Exception as e:
        print(f"fx nabzesh {cur}: {type(e).__name__} {getattr(getattr(e, 'response', None), 'status_code', '')}", file=sys.stderr)
        return None
    lo, hi = bounds(cur, usd)
    return next((x for x in ((v, v * 1000) if cur == "gold" else (v,)) if lo <= x <= hi), None)



_JSON: dict = {}


def jget(url: str, site: str | None = None, params: dict | None = None):
    key = (url, json.dumps(params, sort_keys=True))
    if key not in _JSON:
        _JSON[key] = _jget(url, site, params)
    return _JSON[key]


def _jget(url: str, site: str | None, params: dict | None):
    headers = {"Accept": "application/json", **({"Referer": site + "/"} if site else {})}
    if cffi:
        r = cffi.get(url, params=params, headers=headers, impersonate="chrome", timeout=20)
    else:
        r = requests.get(url, params=params, headers={**HEADERS, **headers}, timeout=20)
    r.raise_for_status()
    return r.json()


def _num(v) -> float | None:
    try:
        n = float(str(v).replace(",", ""))
    except (TypeError, ValueError):
        return None
    return n if n > 0 else None


def _mid(a, b) -> float | None:
    a, b = _num(a), _num(b)
    return (a + b) / 2 if a and b else a or b


def _wallex(js):
    return next((_num(m["stats"]["lastPrice"]) for m in js["result"]["symbols"].values()
                 if m.get("baseAsset") == "USDT" and m.get("quoteAsset") == "TMN"), None)


def _exir(js):
    return _num(js["usdt-irt"]["last"])


def _tabdeal(js):
    return next((_num(q["IRT"]["price"]) for c, q in js["currencies"].items() if c.upper() == "USDT" and q.get("IRT")), None)


def _omp(js):  # Rial
    return next((_num(m["price"]) for m in js["data"] if m.get("baseCurrencyId", "").upper() == "USDT"
                 and m.get("quoteCurrencyId") == "IRR" and m.get("status") == "LISTED"), None)


def _ramz(js):  # Rial
    return next((_num(((p.get("financial") or {}).get("last24h") or {}).get("close")) for p in js["data"]
                 if p["quote_currency_symbol"]["en"] == "irr" and p["base_currency_symbol"]["en"].split()[0].upper() == "USDT"), None)


def _bitpin(js):
    return next((_num(t["price"]) for t in js if t.get("symbol") == "USDT_IRT"), None)


def _okex(js):
    return next((_mid(t.get("buyAmt"), t.get("sellAmt")) for t in js if t.get("asset") == "USDT"), None)


def _milli(js):  # Rial per milligram -> toman per gram
    p = _num(js["data"]["price18"])
    return p * 100 if p else None


def _wallgold(js):
    side = {r.get("side"): r.get("price") for r in js["result"] if r.get("symbol") == "GLD_18C_750TMN"}
    return _mid(side.get("buy"), side.get("sell"))


def _melligold(js):
    return _mid(js["data"]["price_buy"], js["data"]["price_sell"])


def _daric(js):
    return _mid(js["Data"]["BestSellPrice"], js["Data"]["BestBuyPrice"])


def _guard_cur(code):
    return lambda js: next((_num(i["sell_price"]["value"]) for i in js["data"]["currency_prices"]["items"] if i.get("code") == code), None)


def _guard_gold(slug):
    return lambda js: next((_num(i["price"]) for i in js["data"]["gold_prices"]["items"] if i.get("slug") == slug), None)


def _guard_usdt(js):
    return next((_num(i["price_toman"]) for i in js["data"]["crypto_prices"]["items"] if i.get("symbol") == "USDT"), None)


HAMED = "https://market.hamedsaghafi.com/market.json"  # robots.txt allows it (only /api/ is closed)


def _hamed(key, div):  # rial quotes need div=10
    def parse(js):
        v = _num((js["q"].get(key) or {}).get("v"))
        return v / div if v else None
    return parse


# Nobitex times out from GitHub's servers, so it is read through our relay (worker-nobitex/). Rial; usdt pairs in USDT.
NOBITEX = "https://nobitex-relay.ezaccess14ea188.workers.dev/"


def _nobitex_usdt(js):  # Rial
    return _num(js["stats"]["usdt-rls"]["latest"])


GUARD = "https://app.guardnet.qzz.io/api/prices"  # the JSON behind app.guardnet.qzz.io (toman)
# (currency, label, url, site, params, parser): public endpoints taken from the iran-crypto-mcp / iran-gold-mcp sources
API = [
    ("usdt", "wallex.ir", "https://api.wallex.ir/v1/markets", None, None, _wallex),
    ("usdt", "exir.io", "https://api.exir.io/v2/ticker/all", None, None, _exir),
    ("usdt", "tabdeal.org", "https://api-web.tabdeal.org/r/plots/currencies/dynamic-info/", None, None, _tabdeal),
    ("usdt", "ompfinex.com", "https://api.ompfinex.com/v2/market", None, None, _omp),
    ("usdt", "ramzinex.com", "https://api.ramzinex.ir/exchange/api/v1.0/exchange/pairs", None, None, _ramz),
    ("usdt", "bitpin.ir", "https://api.bitpin.ir/api/v1/mkt/tickers/", None, None, _bitpin),
    ("usdt", "nobitex.ir", NOBITEX, None, None, _nobitex_usdt),
    ("usdt", "ok-ex.io", "https://azapi.ok-ex.io/api/v1/asset/otc/tickers", None, None, _okex),
    *[(c, "guardnet.qzz.io", GUARD, None, None, _guard_cur(c)) for c in ("usd", "aed", "afn", "pkr")],
    ("usdt", "guardnet.qzz.io", GUARD, None, None, _guard_usdt),
    ("gold", "guardnet.qzz.io", GUARD, None, None, _guard_gold("18ayar")),
    ("coin", "guardnet.qzz.io", GUARD, None, None, _guard_gold("sekkeh")),
    ("gold", "milli.gold", "https://milli.gold/api/v1/public/milli-price/external", "https://milli.gold", None, _milli),
    ("gold", "wallgold.ir", "https://api.wallgold.ir/api/v1/prices", "https://wallgold.ir", None, _wallgold),
    ("gold", "melligold.com", "https://melligold.com/api/v1/exchange/buy-sell-price/", "https://melligold.com",
     {"symbol": "XAU18", "format": "json"}, _melligold),
    *[(c, "hamedsaghafi.com", HAMED, None, None, _hamed(k, d)) for c, k, d in (
        ("usd", "price_dollar_rl", 10), ("usdt", "crypto-tether-irr", 10), ("gold", "geram18", 10), ("coin", "sekee", 10),
        ("afn", "price_afn", 10), ("pkr", "price_pkr", 10), ("aed", "price_aed", 10), ("brent", "oil_brent", 1))],
    ("gold", "daric.gold", "https://apisc.daric.gold/loan/api/v1/User/Collateral/GetGoldlPrice", "https://daric.gold", None, _daric),
]


# Public Telegram channels that post a rate every minute (read through the t.me/s/<channel> web preview).
# (currency, source label, channel). The price is the newest "<number> IRT" post (IRT = toman).
TG_MAX_AGE_S = 15 * 60  # the channel posts every minute: an older last post means it stopped, so don't trust it
TG_PRICE = re.compile(r"(\d[\d,٬]*(?:\.\d+)?)\s*IRT\b")
AED_MAX_AGE_S = 30 * 60  # dirham channels post only when the price moves; older than this is left out
# (currency, source label, channel, price pattern, max age); the pattern's groups joined are the number
TG = [("usdt", "t.me/tetherpriceFa", "tetherpriceFa", TG_PRICE, TG_MAX_AGE_S),
      *[("aed", f"t.me/{c}", c, re.compile(rx), AED_MAX_AGE_S) for c, rx in (
          ("DHSGROUPDUBAI", r"DHS\W{0,12}(\d{2,3})[,٬]?(\d{3})(?!\d)"),  # 🔘DHS*🇦🇪83100
          ("das_cash", r"درهم\s*دبی\D{0,10}(\d{2,3})[.,٬]?(\d{3})(?!\d)"),  # نرخ فروش درهم دبی83.500
          ("DHS_Dirham", r"Dirham_DHS\D{0,12}(\d{2,3})[,٬]?(\d{3})(?!\d)"))]]  # #Dirham_DHS 🇦🇪 72,380


def parse_tg(html: str, now: datetime | None = None, pattern: re.Pattern = TG_PRICE, max_age: int = TG_MAX_AGE_S) -> float | None:
    """Newest post of a t.me/s page that matches the price pattern and is fresh enough -> toman."""
    now = now or datetime.now(timezone.utc)
    for msg in reversed(BeautifulSoup(html, "html.parser").select(".tgme_widget_message")):
        box, stamp = msg.select_one(".tgme_widget_message_text"), msg.select_one("time[datetime]")
        m = pattern.search(digits_to_ascii(unicodedata.normalize("NFKC", box.get_text(" ", strip=True)))) if box else None  # NFKC: 𝐃𝐇𝐒 -> DHS
        if not m:
            continue  # an ad or announcement: look at the post before it
        try:
            age = (now - datetime.fromisoformat(stamp["datetime"])).total_seconds()
        except (TypeError, ValueError, KeyError):
            return None  # no readable time: can't tell if it is fresh
        return float("".join(m.groups()).replace(",", "").replace("٬", "")) if age <= max_age else None
    return None


def fetch_tg(entry, usd: float) -> float | None:
    cur, label, channel, pattern, max_age = entry
    try:
        r = requests.get(f"https://t.me/s/{channel}", headers=HEADERS, timeout=20)
        r.raise_for_status()
        v = parse_tg(r.text, pattern=pattern, max_age=max_age)
    except Exception as e:
        print(f"fx tg {cur} {label}: {type(e).__name__} {getattr(getattr(e, 'response', None), 'status_code', '')}", file=sys.stderr)
        return None
    lo, hi = bounds(cur, usd)
    return next((v / d for d in (1, 10) if v and lo <= v / d <= hi), None)


def fetch_api(entry, usd: float) -> float | None:
    cur, label, url, site, params, parse = entry
    try:
        v = parse(jget(url, site, params))
    except Exception as e:
        print(f"fx api {cur} {label}: {type(e).__name__} {getattr(getattr(e, 'response', None), 'status_code', '')}", file=sys.stderr)
        return None
    lo, hi = bounds(cur, usd)
    return next((v / d for d in ((1,) if cur in ("gold", "coin", "brent") or label == "hamedsaghafi.com" else (1, 10)) if v and lo <= v / d <= hi), None)  # USDT: rial feeds /10


# ---- Dollar estimates (shown as separate cards, next to the plain dollar) ----
AED_PEG = 3.6725  # the dirham is pegged to the dollar, so AED toman x 3.6725 ~ USD toman
BTC_SANITY = 0.25  # an implied dollar further than 25% from the reference rate is a bad quote, not a price


def _btc_wallex(js):
    return next((_num(m["stats"]["lastPrice"]) for m in js["result"]["symbols"].values()
                 if m.get("baseAsset") == "BTC" and m.get("quoteAsset") == "TMN"), None)


def _btc_exir(js):
    return _num(js["btc-irt"]["last"])


def _btc_tabdeal(js):
    return next((_num(q["IRT"]["price"]) for c, q in js["currencies"].items() if c.upper() == "BTC" and q.get("IRT")), None)


def _btc_omp(js):  # Rial
    return next((_num(m["price"]) for m in js["data"] if m.get("baseCurrencyId", "").upper() == "BTC"
                 and m.get("quoteCurrencyId") == "IRR" and m.get("status") == "LISTED"), None)


def _btc_ramz(js):  # Rial
    return next((_num(((p.get("financial") or {}).get("last24h") or {}).get("close")) for p in js["data"]
                 if p["quote_currency_symbol"]["en"] == "irr" and p["base_currency_symbol"]["en"].split()[0].upper() == "BTC"), None)


def _btc_bitpin(js):
    return next((_num(t["price"]) for t in js if t.get("symbol") == "BTC_IRT"), None)


def _btc_nobitex(js):  # Rial
    return _num(js["stats"]["btc-rls"]["latest"])


def _usdt_usd() -> float:
    """USDT in real dollars from an independent global exchange; a USDT price is never assumed to be USD."""
    v = _num(jget("https://api.coinbase.com/v2/prices/USDT-USD/spot")["data"]["amount"])
    if not v or not 0.97 <= v <= 1.03:
        raise ValueError("USDT/USD unavailable or implausible")
    return v


def _btc_nobitex_usd(js):
    return _num(js["stats"]["btc-usdt"]["latest"]) * _usdt_usd()


# (label, url, params, parser): BTC priced in toman on Iranian exchanges (rial feeds are fixed by the sanity check below)
BTC_TOMAN = [
    ("wallex.ir", "https://api.wallex.ir/v1/markets", None, _btc_wallex),
    ("exir.io", "https://api.exir.io/v2/ticker/all", None, _btc_exir),
    ("tabdeal.org", "https://api-web.tabdeal.org/r/plots/currencies/dynamic-info/", None, _btc_tabdeal),
    ("ompfinex.com", "https://api.ompfinex.com/v2/market", None, _btc_omp),
    ("ramzinex.com", "https://api.ramzinex.ir/exchange/api/v1.0/exchange/pairs", None, _btc_ramz),
    ("bitpin.ir", "https://api.bitpin.ir/api/v1/mkt/tickers/", None, _btc_bitpin),
    ("nobitex.ir", NOBITEX, None, _btc_nobitex),
]
# BTC priced in dollars on global exchanges (US-friendly: GitHub runners are in the US, so no Binance.com)
BTC_USD = [
    ("coinbase.com", "https://api.coinbase.com/v2/prices/BTC-USD/spot", None, lambda js: _num(js["data"]["amount"])),
    ("kraken.com", "https://api.kraken.com/0/public/Ticker", {"pair": "XBTUSD"},
     lambda js: _num(next(iter(js["result"].values()))["c"][0])),
    ("bitstamp.net", "https://www.bitstamp.net/api/v2/ticker/btcusd/", None, lambda js: _num(js["last"])),
    ("gemini.com", "https://api.gemini.com/v1/pubticker/btcusd", None, lambda js: _num(js["last"])),
    ("nobitex.ir (تتری)", NOBITEX, None, _btc_nobitex_usd),  # BTC/USDT x USDT/USD
]


def fetch_btc(entry) -> float | None:
    label, url, params, parse = entry
    try:
        return parse(jget(url, None, params))
    except Exception as e:
        print(f"fx btc {label}: {type(e).__name__} {getattr(getattr(e, 'response', None), 'status_code', '')}", file=sys.stderr)
        return None


def sarafi_btc(text: str) -> float | None:
    m = re.search(r"BTC Bitcoin ([\d,]+(?:\.\d+)?)", text)
    return _num(m[1]) if m else None  # no timestamp there: fx_rate's 2% median filter drops a stale one


def btc_raw(toman: list[tuple[str, float]], usd: list[tuple[str, float]], ref: float) -> dict:
    """Raw BTC quotes for fx_rate. Rial feeds are /10; ref (plain dollar) only rejects unrealistic quotes."""
    out = {"toman": [], "usd": [{"s": s, "v": v} for s, v in usd if v and v > 0]}
    if out["usd"]:
        u = statistics.median(x["v"] for x in out["usd"])
        for label, raw in toman:
            v = next((raw / d for d in (1, 10) if abs(raw / d / (u * ref) - 1) <= BTC_SANITY), None)
            if v:
                out["toman"].append({"s": label, "v": v})
    return out


DEAD: set[str] = set()  # urls answering 404: no point rendering them in a browser


def fetch_plain(url: str) -> str:
    try:
        r = requests.get(url, headers=HEADERS, timeout=25)
        r.raise_for_status()
        return to_text(r.text)
    except Exception as e:
        status = getattr(getattr(e, "response", None), "status_code", "")
        if status == 404:
            DEAD.add(url)
        print(f"fx fetch {url}: {type(e).__name__} {status}", file=sys.stderr)
        return ""


def update_health(health: dict, key: str, text: str, got: bool) -> list[str]:
    """Track consecutive misses. Only a source that has worked before can raise an alert (guessed URLs stay quiet)."""
    h = health.setdefault(key, {"worked": False, "fails": 0})
    alerts = []
    if got:
        if h["fails"] >= FAIL_ALERT:
            alerts.append(f"✅ {text}: دوباره جواب داد")
        h.update(worked=True, fails=0)
    else:
        h["fails"] += 1
        if h["worked"] and h["fails"] == FAIL_ALERT:
            alerts.append(f"⚠️ {text}: چند بار پیاپی قیمت نداد (دسترسی قطع شده یا ظاهر صفحه عوض شده)")
    return alerts


def record(data: dict, cfg: dict, history: list) -> list:
    """Put the final rate into the 24h price history and return the longer exchange-rate history."""
    res = fx_rate.compute(data.get("fx"), cfg)
    rate, final = fx_rate.effective(data, cfg)
    if final and data.get("history"):
        last = data["history"][-1]
        last.setdefault("ra", last.get("r"))  # keep the ArzDigital figure
        last["r"] = rate
    row = {"t": data["fx"]["updated"], "rate": res["rate"], "used": rate, "aed": res["aed"], "btc": res["btc"],
           "usd": res["usd"], "usdt": res["usdt"], "settings": fx_rate.settings(cfg),
           "off": [k for k in cfg.get("off", []) if k.startswith("fx|")]}
    cutoff = datetime.now(timezone.utc) - timedelta(days=FX_HISTORY_DAYS)
    return [h for h in history if datetime.fromisoformat(h["t"].replace("Z", "+00:00")) >= cutoff] + [row]


def main() -> None:
    data = json.loads(OUTPUT.read_text(encoding="utf-8"))
    health = data.setdefault("fx_health", {})
    try:
        alerts = run(data, health)
    except Exception as e:  # keep the spice update; tell the group after repeated crashes
        print(f"fx crashed: {type(e).__name__}: {e}", file=sys.stderr)
        health.setdefault("_crash", {"worked": True, "fails": 0})
        alerts = update_health(health, "_crash", "بخش ارز و طلا (خطای برنامه)", False)
        data["alerts"] = alerts
        OUTPUT.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        raise
    alerts += update_health(health, "_crash", "بخش ارز و طلا", True)
    # Alerts are transition events (3rd miss / recovery): never keep an old one, or the bots re-send it every run.
    if alerts:
        data["alerts"] = alerts
    else:
        data.pop("alerts", None)
    if "fx" in data:
        save_history(data)
    OUTPUT.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def save_history(data: dict) -> None:
    try:
        history = json.loads(FX_HISTORY.read_text(encoding="utf-8")) if FX_HISTORY.exists() else []
        history = record(data, fx_rate.load_config()[0], history)
        FX_HISTORY.write_text(json.dumps(history, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    except (ValueError, KeyError, TypeError) as e:  # a broken history file must not lose this run's prices
        print(f"fx history: {type(e).__name__}: {e}", file=sys.stderr)


def run(data: dict, health: dict) -> list[str]:
    usd = float(data["usd_toman"])
    urls = sorted({u for _, _, u in PLAN} | {SARAFI})
    with ThreadPoolExecutor(8) as ex:
        texts = dict(zip(urls, ex.map(fetch_plain, urls)))
    found: dict[tuple[str, str], float] = {}
    for pass_no in (1, 2):
        missing = [(c, s, u) for c, s, u in PLAN if (c, s) not in found]
        if pass_no == 2:  # JS-rendered pages: retry the failed ones in a real browser, within a time budget
            start = time.time()
            for u in sorted({u for _, _, u in missing} - DEAD):
                if time.time() - start > RENDER_BUDGET_S:
                    break
                try:
                    texts[u] = to_text(render_html(u))
                except Exception as e:
                    print(f"fx render {u}: {type(e).__name__}", file=sys.stderr)
        for c, s, u in missing:
            v = extract(c, s, texts.get(u, ""), usd)
            if v:
                found[(c, s)] = v
    for shared in (GUARD, HAMED, NOBITEX):  # one reply serves many entries: fetch it once before the parallel calls
        try:
            jget(shared)
        except Exception:
            pass  # each entry reports its own failure below
    with ThreadPoolExecutor(8) as ex:
        api_vals = list(ex.map(lambda e: fetch_api(e, usd), API))
    tg_vals = [fetch_tg(e, usd) for e in TG]
    api_found = {(e[0], e[1]): v for e, v in zip(API + TG, api_vals + tg_vals) if v}
    for e, v in zip(API + TG, api_vals + tg_vals):
        print(f"fx {e[0]} {e[1]}: {v or 'none'}")
    items, alerts = [], []
    for cur, (name, *_rest) in SPEC.items():
        nab = fetch_nabzesh(cur, usd)
        print(f"fx {cur} nabzesh.ir: {nab or 'none'}")
        vals = ([("arzdigital.com", usd)] if cur == "usd" else []) + [(s, found[(c, s)]) for c, s, _ in PLAN if c == cur and (c, s) in found]
        vals += [(lbl, v) for (c, lbl), v in api_found.items() if c == cur]
        if nab:
            vals.append(("nabzesh.ir", nab))
        for e in API + [x for x in TG if x[0] != "aed"]:  # dirham channels are silent for hours: no outage alerts
            if e[0] == cur:
                alerts += update_health(health, f"{cur}|{e[1]}", f"{e[1]} برای {name}", (e[0], e[1]) in api_found)
        if cur in NABZESH:
            alerts += update_health(health, f"{cur}|nabzesh.ir", f"nabzesh.ir برای {name}", bool(nab))
        for c, s_, _ in PLAN:
            if c == cur:
                alerts += update_health(health, f"{cur}|{s_}", f"{s_} برای {name}", (c, s_) in found)
        for c, s, _ in PLAN:
            if c == cur:
                print(f"fx {cur} {s}: {found.get((c, s), 'none')}")
        vals = list({s: (s, v) for s, v in reversed(vals)}.values())[::-1]  # one value per source: the first wins
        if vals:
            unit = USD_UNIT.get(cur)
            items.append({"id": cur, "name": name, **({"unit": unit} if unit else {}),
                          **aggregate(vals, digits=2 if unit else None)})
    with ThreadPoolExecutor(8) as ex:
        btc_t = list(ex.map(fetch_btc, BTC_TOMAN))
        btc_u = list(ex.map(fetch_btc, BTC_USD))
    btc_u.append(sarafi_btc(texts.get(SARAFI, "")))
    usd_book = BTC_USD + [("sarafi.af",)]
    for entry, v in zip(BTC_TOMAN + usd_book, btc_t + btc_u):
        print(f"fx btc {entry[0]}: {v or 'none'}")
        alerts += update_health(health, f"btc|{entry[0]}", f"{entry[0]} برای بیت‌کوین", bool(v))
    data["fx"] = {"updated": datetime.now(timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z"), "items": items,
                  "btc": btc_raw([(e[0], v) for e, v in zip(BTC_TOMAN, btc_t) if v],
                                 [(e[0], v) for e, v in zip(usd_book, btc_u) if v], usd)}
    print(json.dumps(data["fx"], ensure_ascii=False))
    return alerts


if __name__ == "__main__":
    main()
