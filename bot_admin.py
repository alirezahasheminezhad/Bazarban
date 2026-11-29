#!/usr/bin/env python3
"""Admin commands of the Telegram bot -> config.json (the same file the site saves).

Runs at the start of every price update, so a command takes effect within ~15 minutes.
Env: TELEGRAM_BOT_TOKEN, TELEGRAM_ADMIN_IDS (comma-separated user ids). Without both it does nothing.
Messages from anyone else are ignored.
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

import requests

import fx_rate

CONFIG = Path("config.json")
GROUPS = {"usd": "دلار", "usdt": "تتر", "aed": "درهم", "btc_irt": "بیت‌کوین (تومان)", "btc_usd": "بیت‌کوین (دلار)"}
HELP = """⚙️ تنظیمات نرخ ارز
/fx وضعیت بخش‌ها
/sources usd وضعیت منابع (usd، usdt، aed، btc_irt، btc_usd)
/on نام ، /off نام  مثال: /off btc
/off گروه منبع  مثال: /off usd tgju.org
/factor 3.6725 ضریب درهم
تغییرها از اجرای بعدی (حداکثر ۱۵ دقیقه) اعمال می‌شود."""


def known_sources(data: dict, group: str) -> list[str]:
    fx = data.get("fx", {})
    if group.startswith("btc_"):
        rows = fx.get("btc", {}).get("toman" if group == "btc_irt" else "usd", [])
    else:
        rows = next((i["sources"] for i in fx.get("items", []) if i["id"] == group), [])
    return [x["s"] for x in rows]


def apply_command(text: str, cfg: dict, data: dict) -> tuple[str, bool]:
    """Change cfg in place. Returns (reply, changed)."""
    cmd, *args = text.split()
    cmd = cmd.split("@")[0].lower()
    s, off = fx_rate.settings(cfg), set(cfg.get("off") or [])
    if cmd == "/fx":
        rows = [f"{'✅' if s[k] else '❌'} {k}: {label}" for k, label in fx_rate.LABELS.items()]
        return "\n".join([*rows, f"ضریب درهم: {s['aed_factor']}", "", HELP]), False
    if cmd == "/sources" and len(args) == 1 and args[0] in GROUPS:
        g = args[0]
        names = sorted(set(known_sources(data, g)) | {k.split("|", 2)[2] for k in off if k.startswith(f"fx|{g}|")})
        return "\n".join([f"منابع {GROUPS[g]}:", *[f"{'❌' if f'fx|{g}|{n}' in off else '✅'} {n}" for n in names]]), False
    if cmd in ("/on", "/off") and len(args) == 1 and args[0] in fx_rate.LABELS:
        s[args[0]] = cmd == "/on"
        reply = f"{fx_rate.LABELS[args[0]]}: {'روشن' if cmd == '/on' else 'خاموش'} شد."
    elif cmd in ("/on", "/off") and len(args) == 2 and args[0] in GROUPS:
        g, name = args
        key = f"fx|{g}|{name}"
        if name not in known_sources(data, g) and key not in off:
            return f"منبع «{name}» در {GROUPS[g]} پیدا نشد. فهرست: /sources {g}", False
        off.discard(key) if cmd == "/on" else off.add(key)
        reply = f"{name} در {GROUPS[g]}: {'روشن' if cmd == '/on' else 'خاموش'} شد."
    elif cmd == "/factor" and len(args) == 1:
        try:
            f = float(args[0])
        except ValueError:
            f = 0
        if not 3 <= f <= 4.5:
            return "ضریب باید عددی بین ۳ و ۴٫۵ باشد.", False
        s["aed_factor"], reply = f, f"ضریب درهم: {f}"
    elif cmd in ("/start", "/help", "/on", "/off", "/sources", "/factor"):
        return HELP, False
    else:
        return "", False
    cfg["off"] = sorted(off)
    cfg["fx"] = {**s, "rev": datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")}
    return reply, True


def process(updates: list, admins: set[str], cfg: dict, data: dict) -> tuple[list[tuple[int, str]], bool]:
    replies, changed = [], False
    for u in updates:
        m = u.get("message") or {}
        text = (m.get("text") or "").strip()
        if str((m.get("from") or {}).get("id")) not in admins or not text.startswith("/"):
            continue
        reply, c = apply_command(text, cfg, data)
        changed |= c
        if reply:
            replies.append((m["chat"]["id"], reply))
    return replies, changed


def push_config(cfg: dict) -> None:
    CONFIG.write_text(json.dumps(cfg, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    who = ["-c", "user.name=github-actions[bot]", "-c", "user.email=41898282+github-actions[bot]@users.noreply.github.com"]
    subprocess.run(["git", *who, "commit", "-q", "-m", "Bot settings from Telegram", "config.json"], check=True)
    subprocess.run(["git", "push", "-q", "origin", "HEAD:main"], check=True)  # rejected if main moved: retried next run


def main() -> None:
    token = os.environ.get("TELEGRAM_BOT_TOKEN")
    admins = {x.strip() for x in os.environ.get("TELEGRAM_ADMIN_IDS", "").split(",") if x.strip()}
    if not token or not admins:
        print("bot admin: TELEGRAM_BOT_TOKEN / TELEGRAM_ADMIN_IDS not set; skipped")
        return

    def api(method: str, **body):
        try:
            r = requests.post(f"https://api.telegram.org/bot{token}/{method}", json=body, timeout=30)
            r.raise_for_status()
            return r.json()["result"]
        except requests.RequestException as e:  # the URL holds the token: never print the exception itself
            raise SystemExit(f"bot admin: {method} failed ({type(e).__name__} {getattr(e.response, 'status_code', '')})")

    updates = api("getUpdates", allowed_updates=["message"])
    if not updates:
        return
    cfg, valid = fx_rate.load_config(str(CONFIG))
    if not valid:
        raise SystemExit("bot admin: config.json is invalid; fix it before changing settings")
    try:
        data = json.loads(Path("data.json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        data = {}
    replies, changed = process(updates, admins, cfg, data)
    if changed:
        push_config(cfg)  # before confirming the updates, so a failed push keeps the commands
    api("getUpdates", offset=updates[-1]["update_id"] + 1, limit=1)
    for chat, text in replies:
        try:
            api("sendMessage", chat_id=chat, text=text)
        except SystemExit as e:
            print(e, file=sys.stderr)


if __name__ == "__main__":
    main()
