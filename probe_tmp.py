# Temporary: what each failing public price source returns from a GitHub runner.
import re
from curl_cffi import requests as cffi
from playwright.sync_api import sync_playwright

URLS = """https://app.guardnet.qzz.io/api/prices
https://api.ramzinex.ir/exchange/api/v1.0/exchange/pairs
https://apisc.daric.gold/loan/api/v1/User/Collateral/GetGoldlPrice
https://api.nabzesh.ir/v1/currencies/USD?quote=IRT
https://milli.gold/api/v1/public/milli-price/external
https://melligold.com/api/v1/exchange/buy-sell-price/?symbol=XAU18&format=json
https://api-web.tabdeal.org/r/plots/currencies/dynamic-info/
https://api.bitpin.ir/api/v1/mkt/tickers/
https://bitpin.ir/academy/live/currency/usd/
https://tabdeal.org/convert/usd-irr
https://pishkhanak.com/economy
https://kifpool.me/live/currency""".split()

def snippets(text):
    text = re.sub(r"\s+", " ", text)
    out = []
    for word in ("دلار", "تتر", "طلا", "USDT"):
        out += [text[m.start():m.start() + 90] for m in list(re.finditer(word, text))[:3]]
    return out or [text[:200]]

with sync_playwright() as pw:
    browser = pw.chromium.launch()
    for url in URLS:
        print("=====", url)
        try:
            r = cffi.get(url, impersonate="chrome", timeout=15)
            print("plain", r.status_code, r.headers.get("content-type", "")[:30], len(r.text))
        except Exception as e:
            print("plain", type(e).__name__, str(e)[:120])
        page = browser.new_page(locale="fa-IR", timezone_id="Asia/Tehran")
        try:
            r = page.goto(url, timeout=30000, wait_until="domcontentloaded")
            page.wait_for_timeout(8000)
            print("browser", r.status, "title:", page.title()[:80])
            for s in snippets(page.inner_text("body")):
                print("   ", s)
        except Exception as e:
            print("browser", type(e).__name__, str(e).splitlines()[0][:140])
        page.close()
    browser.close()
