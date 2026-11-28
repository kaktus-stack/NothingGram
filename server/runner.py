#!/usr/bin/env python3
"""Single-entrypoint supervisor for H1cloud Basic / Pterodactyl container."""

import os
import signal
import subprocess
import sys
import time

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PWRP_BIN = os.path.join(BASE_DIR, "pwrp")
SERVER_SCRIPT = os.path.join(BASE_DIR, "nothinggram_badge_server.py")

ENV = os.environ.copy()
ENV["HOME"] = BASE_DIR
ENV["PYTHONUNBUFFERED"] = "1"

procs = {}
running = True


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


def ensure_executable():
    if os.path.exists(PWRP_BIN):
        os.chmod(PWRP_BIN, 0o755)
    portwarp_dir = os.path.join(BASE_DIR, ".portwarp")
    if os.path.isdir(portwarp_dir):
        os.chmod(portwarp_dir, 0o700)
        creds = os.path.join(portwarp_dir, "credentials.json")
        if os.path.exists(creds):
            os.chmod(creds, 0o600)


def start_api():
    print("[Runner] Starting nothinggram_badge_server.py...", flush=True)
    return subprocess.Popen([sys.executable, SERVER_SCRIPT], cwd=BASE_DIR, env=ENV)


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


def main():
    ensure_executable()
    procs["api"] = start_api()
    procs["pwrp"] = start_pwrp_daemon()
    time.sleep(3)
    connect_tunnels()

    last_connect_check = time.time()
    while running:
        time.sleep(5)
        if procs["api"].poll() is not None:
            print(f"[Runner] API exited ({procs['api'].returncode}), restarting...", flush=True)
            time.sleep(2)
            procs["api"] = start_api()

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
