#!/usr/bin/env python3
"""Single-entrypoint supervisor for H1cloud Basic / Pterodactyl container.

Supervises:
  - nothinggram_badge_server.py (HTTP API + GitHub OTA sync)
  - pwrp daemon (Portwarp tunnels)
  - nothinggram_bot.py (optional, started when NG_BOT_TOKEN or .bot_token is set)

Exit code 42 from nothinggram_bot.py triggers an immediate restart with a
15-second health window; if the new version crashes within that window and
nothinggram_bot.py.bak exists, the supervisor automatically rolls back.
"""

import os
import shutil
import signal
import subprocess
import sys
import time

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PWRP_BIN = os.path.join(BASE_DIR, "pwrp")
SERVER_SCRIPT = os.path.join(BASE_DIR, "nothinggram_badge_server.py")
BOT_SCRIPT = os.path.join(BASE_DIR, "nothinggram_bot.py")
BOT_BAK_SCRIPT = os.path.join(BASE_DIR, "nothinggram_bot.py.bak")
BOT_TOKEN_FILE = os.path.join(BASE_DIR, ".bot_token")
BOT_ADMIN_FILE = os.path.join(BASE_DIR, ".admin_id")
BOT_ROLLBACK_FLAG = os.path.join(BASE_DIR, ".rollback_notice")

BOT_RESTART_EXIT_CODE = 42
BOT_ROLLBACK_WINDOW_SEC = 15

ENV = os.environ.copy()
ENV["HOME"] = BASE_DIR
ENV["PYTHONUNBUFFERED"] = "1"

procs = {}
running = True
bot_started_at = 0.0
bot_awaiting_health = False


def shutdown(signum, frame):
    global running
    running = False
    for name, p in list(procs.items()):
        if p and p.poll() is None:
            print(f"[Runner] Stopping {name}...", flush=True)
            p.terminate()
    sys.exit(0)


signal.signal(signal.SIGTERM, shutdown)
signal.signal(signal.SIGINT, shutdown)


def _chmod_secret(path):
    if os.path.exists(path):
        try:
            os.chmod(path, 0o600)
        except OSError:
            pass


def ensure_executable():
    if os.path.exists(PWRP_BIN):
        os.chmod(PWRP_BIN, 0o755)
    portwarp_dir = os.path.join(BASE_DIR, ".portwarp")
    if os.path.isdir(portwarp_dir):
        os.chmod(portwarp_dir, 0o700)
        _chmod_secret(os.path.join(portwarp_dir, "credentials.json"))
    _chmod_secret(os.path.join(BASE_DIR, ".admin_secret"))
    _chmod_secret(BOT_TOKEN_FILE)
    _chmod_secret(BOT_ADMIN_FILE)


def has_bot_token():
    if os.environ.get("NG_BOT_TOKEN", "").strip():
        return True
    if os.path.exists(BOT_TOKEN_FILE):
        try:
            with open(BOT_TOKEN_FILE, "r", encoding="utf-8") as f:
                return bool(f.read().strip())
        except OSError:
            return False
    return False


def start_api():
    print("[Runner] Starting nothinggram_badge_server.py...", flush=True)
    return subprocess.Popen([sys.executable, SERVER_SCRIPT], cwd=BASE_DIR, env=ENV)


def start_bot():
    global bot_started_at
    bot_started_at = time.time()
    print("[Runner] Starting nothinggram_bot.py...", flush=True)
    return subprocess.Popen([sys.executable, BOT_SCRIPT], cwd=BASE_DIR, env=ENV)


def start_pwrp_daemon():
    print("[Runner] Starting pwrp daemon...", flush=True)
    return subprocess.Popen([PWRP_BIN, "daemon", "run"], cwd=BASE_DIR, env=ENV)


def connect_tunnels():
    try:
        res = subprocess.run(
            [PWRP_BIN, "connect", "--all", "--save", "--detach"],
            cwd=BASE_DIR,
            env=ENV,
            timeout=25,
            capture_output=True,
            text=True,
        )
        out = (res.stdout or "") + (res.stderr or "")
        print(f"[Runner] pwrp connect exit={res.returncode}: {out.strip()}", flush=True)
    except Exception as e:
        print(f"[Runner] pwrp connect error: {e}", flush=True)


def rollback_bot(reason):
    if not os.path.exists(BOT_BAK_SCRIPT):
        print(f"[Runner] Cannot rollback bot ({reason}): no .bak file", flush=True)
        return False
    try:
        shutil.copy2(BOT_BAK_SCRIPT, BOT_SCRIPT)
        with open(BOT_ROLLBACK_FLAG, "w", encoding="utf-8") as f:
            f.write(reason + "\n")
        print(f"[Runner] Rolled back nothinggram_bot.py from .bak ({reason})", flush=True)
        return True
    except Exception as e:
        print(f"[Runner] Bot rollback failed: {e}", flush=True)
        return False


def main():
    global bot_awaiting_health
    ensure_executable()
    procs["api"] = start_api()
    procs["pwrp"] = start_pwrp_daemon()

    if os.path.exists(BOT_SCRIPT) and has_bot_token():
        procs["bot"] = start_bot()
    else:
        print("[Runner] Bot skipped (set NG_BOT_TOKEN or create .bot_token next to nothinggram_bot.py)", flush=True)

    time.sleep(3)
    connect_tunnels()

    last_connect_check = time.time()
    while running:
        time.sleep(2)

        if procs["api"].poll() is not None:
            print(f"[Runner] API exited ({procs['api'].returncode}), restarting...", flush=True)
            time.sleep(2)
            procs["api"] = start_api()

        # Bot supervision + self-update restart + auto-rollback
        if "bot" in procs:
            rc = procs["bot"].poll()
            if rc is not None:
                alive_sec = time.time() - bot_started_at
                if rc == BOT_RESTART_EXIT_CODE:
                    print("[Runner] Bot requested update/restart (exit 42), restarting...", flush=True)
                    bot_awaiting_health = True
                    time.sleep(1)
                    procs["bot"] = start_bot()
                elif bot_awaiting_health and alive_sec < BOT_ROLLBACK_WINDOW_SEC:
                    rollback_bot(f"crashed with exit={rc} after {alive_sec:.1f}s")
                    bot_awaiting_health = False
                    time.sleep(1)
                    procs["bot"] = start_bot()
                else:
                    print(f"[Runner] Bot exited ({rc}) after {alive_sec:.1f}s, restarting...", flush=True)
                    bot_awaiting_health = False
                    time.sleep(3)
                    procs["bot"] = start_bot()
            elif bot_awaiting_health and (time.time() - bot_started_at) >= BOT_ROLLBACK_WINDOW_SEC:
                print("[Runner] Bot update passed health window", flush=True)
                bot_awaiting_health = False
        elif os.path.exists(BOT_SCRIPT) and has_bot_token():
            # Pick up bot automatically if token was added while container was running
            procs["bot"] = start_bot()

        if procs["pwrp"].poll() is not None:
            print(f"[Runner] pwrp daemon exited ({procs['pwrp'].returncode}), restarting...", flush=True)
            time.sleep(3)
            procs["pwrp"] = start_pwrp_daemon()
            time.sleep(3)
            connect_tunnels()
            last_connect_check = time.time()

        # Re-verify tunnel daemon IPC every 120s
        if time.time() - last_connect_check > 120:
            try:
                hc = subprocess.run([PWRP_BIN, "daemon", "health"], cwd=BASE_DIR, env=ENV, timeout=10)
                if hc.returncode != 0:
                    connect_tunnels()
            except Exception:
                pass
            last_connect_check = time.time()


if __name__ == "__main__":
    main()
