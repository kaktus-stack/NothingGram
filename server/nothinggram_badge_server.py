#!/usr/bin/env python3
"""NothingGram Backend API (Devices, Status Badges & Update Poll)."""

import http.server
import hmac
import json
import os
import re
import secrets
import sqlite3
import threading
import time
import urllib.request
from socketserver import ThreadingMixIn

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PORT = int(os.environ.get("NG_PORT", "3000"))
DB_PATH = os.environ.get("NG_DB_PATH", os.path.join(BASE_DIR, "nothinggram_badges.db"))
SECRET_FILE = os.path.join(BASE_DIR, ".admin_secret")
GITHUB_LATEST_RELEASE_URL = os.environ.get(
    "NG_GITHUB_RELEASE_URL",
    "https://api.github.com/repos/kaktus-stack/NothingGram/releases/latest",
)
GITHUB_SYNC_INTERVAL_SEC = int(os.environ.get("NG_GITHUB_SYNC_SEC", "300"))
DEFAULT_DOWNLOAD_URL = "https://github.com/kaktus-stack/NothingGram/releases/download/v0.1.5/NothingGram-v0.1.5-arm64-v8a.apk"


def load_admin_secret():
    env_secret = os.environ.get("NG_ADMIN_SECRET", "").strip()
    if env_secret:
        return env_secret
    if os.path.exists(SECRET_FILE):
        with open(SECRET_FILE, "r", encoding="utf-8") as f:
            val = f.read().strip()
            if val:
                return val
    token = secrets.token_urlsafe(24)
    with open(SECRET_FILE, "w", encoding="utf-8") as f:
        f.write(token + "\n")
    try:
        os.chmod(SECRET_FILE, 0o600)
    except OSError:
        pass
    print(f"[Auth] Generated admin secret in {SECRET_FILE}")
    return token


ADMIN_SECRET = load_admin_secret()


def init_db():
    with sqlite3.connect(DB_PATH) as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS user_devices (
                user_id INTEGER PRIMARY KEY,
                device_model TEXT NOT NULL,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS user_status_badges (
                user_id INTEGER PRIMARY KEY,
                badge_type TEXT NOT NULL,
                caption TEXT,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS app_version (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                version_name TEXT NOT NULL,
                version_code INTEGER NOT NULL,
                download_url TEXT NOT NULL,
                changelog TEXT,
                file_size INTEGER DEFAULT 0,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        cols = [r[1] for r in conn.execute("PRAGMA table_info(app_version)").fetchall()]
        if "file_size" not in cols:
            conn.execute("ALTER TABLE app_version ADD COLUMN file_size INTEGER DEFAULT 0")
        conn.execute("""
            INSERT OR IGNORE INTO app_version (id, version_name, version_code, download_url, changelog, file_size)
            VALUES (1, '0.1.5', 1266, ?, 'NothingGram v0.1.5', 92397131)
        """, (DEFAULT_DOWNLOAD_URL,))
        conn.commit()


def sync_github_latest_release():
    try:
        req = urllib.request.Request(
            GITHUB_LATEST_RELEASE_URL,
            headers={
                "Accept": "application/vnd.github+json",
                "User-Agent": "NothingGram-OTA-Sync",
            },
        )
        with urllib.request.urlopen(req, timeout=15) as resp:
            rel = json.loads(resp.read().decode("utf-8"))

        tag = str(rel.get("tag_name") or "").strip()
        v_name = tag.lstrip("vV")
        title = str(rel.get("name") or "")
        body = str(rel.get("body") or "").strip()

        m = re.search(r"\((\d{3,6})\)", title) or re.search(r"version[_\s]?code[:=\s]+(\d{3,6})", body, re.I)
        if not m or not v_name:
            return False
        v_code = int(m.group(1))

        apk_url = ""
        apk_size = 0
        for asset in rel.get("assets") or []:
            name = str(asset.get("name") or "")
            if name.lower().endswith(".apk"):
                apk_url = str(asset.get("browser_download_url") or "")
                apk_size = int(asset.get("size") or 0)
                if "arm64" in name.lower():
                    break
        if not apk_url:
            return False

        with sqlite3.connect(DB_PATH) as conn:
            cur = conn.execute("SELECT version_name, version_code, download_url, file_size FROM app_version WHERE id = 1").fetchone()
            if cur and cur[0] == v_name and int(cur[1]) == v_code and cur[2] == apk_url and int(cur[3] or 0) == apk_size:
                return True
            conn.execute("""
                INSERT INTO app_version (id, version_name, version_code, download_url, changelog, file_size, updated_at)
                VALUES (1, ?, ?, ?, ?, ?, datetime('now'))
                ON CONFLICT(id) DO UPDATE SET
                    version_name = excluded.version_name,
                    version_code = excluded.version_code,
                    download_url = excluded.download_url,
                    changelog = excluded.changelog,
                    file_size = excluded.file_size,
                    updated_at = datetime('now')
            """, (v_name, v_code, apk_url, body, apk_size))
            conn.commit()
        print(f"[GitHub Sync] Updated app_version -> {v_name} ({v_code}) size={apk_size}", flush=True)
        return True
    except Exception as e:
        print(f"[GitHub Sync] Skip/error: {e}", flush=True)
        return False


def github_sync_loop():
    time.sleep(2)
    while True:
        sync_github_latest_release()
        time.sleep(max(60, GITHUB_SYNC_INTERVAL_SEC))


def get_current_download_url():
    with sqlite3.connect(DB_PATH) as conn:
        row = conn.execute("SELECT download_url FROM app_version WHERE id = 1").fetchone()
        if row and row[0] and row[0].startswith("http"):
            return row[0]
    return DEFAULT_DOWNLOAD_URL


class ThreadingHTTPServer(ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


class BadgeRequestHandler(http.server.BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        print(f"[HTTP] {self.address_string()} - {fmt % args}", flush=True)

    def _send_json(self, status_code, data, head_only=False):
        payload = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, HEAD, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Admin-Secret")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        if not head_only:
            self.wfile.write(payload)

    def _is_authorized(self, data):
        header_val = self.headers.get("X-Admin-Secret", "").strip()
        body_val = str(data.get("secret", "")).strip() if isinstance(data, dict) else ""
        candidate = header_val or body_val
        return bool(candidate) and hmac.compare_digest(candidate, ADMIN_SECRET)

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, HEAD, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Admin-Secret")
        self.end_headers()

    def do_HEAD(self):
        self._handle_get(head_only=True)

    def do_GET(self):
        self._handle_get(head_only=False)

    def _handle_get(self, head_only=False):
        path = self.path.split("?")[0]

        if path in ("/", "/health"):
            self._send_json(200, {
                "ok": True,
                "service": "NothingGram Device, Badge & Update API",
                "version": "1.2.0"
            }, head_only=head_only)
            return

        if path == "/api/devices":
            with sqlite3.connect(DB_PATH) as conn:
                rows = conn.execute("SELECT user_id, device_model, updated_at FROM user_devices").fetchall()
            devices = {str(r[0]): {"model": r[1], "updated_at": r[2]} for r in rows}
            self._send_json(200, {"ok": True, "count": len(devices), "devices": devices}, head_only=head_only)
            return

        if path == "/api/badges":
            with sqlite3.connect(DB_PATH) as conn:
                rows = conn.execute("SELECT user_id, badge_type, caption, updated_at FROM user_status_badges").fetchall()
            badges = {str(r[0]): {"type": r[1], "caption": r[2] or "", "updated_at": r[3]} for r in rows}
            self._send_json(200, {"ok": True, "count": len(badges), "badges": badges}, head_only=head_only)
            return

        if path in ("/api/version", "/api/update"):
            with sqlite3.connect(DB_PATH) as conn:
                row = conn.execute("SELECT version_name, version_code, download_url, changelog, file_size, updated_at FROM app_version WHERE id = 1").fetchone()
            if row:
                data = {
                    "ok": True,
                    "version_name": row[0],
                    "version_code": row[1],
                    "download_url": row[2],
                    "changelog": row[3] or "",
                    "file_size": row[4] or 0,
                    "updated_at": row[5]
                }
            else:
                data = {"ok": False, "error": "No version configured"}
            self._send_json(200, data, head_only=head_only)
            return

        if path.startswith("/download/") or path.startswith("/downloads/"):
            target_url = get_current_download_url()
            self.send_response(302)
            self.send_header("Location", target_url)
            self.send_header("Access-Control-Allow-Origin", "*")
            self.end_headers()
            return

        self._send_json(404, {"ok": False, "error": "Not found"}, head_only=head_only)

    def do_POST(self):
        path = self.path.split("?")[0]
        try:
            content_length = int(self.headers.get("Content-Length", 0))
            if content_length > 1024 * 1024:
                self._send_json(413, {"ok": False, "error": "Payload too large"})
                return
            body = self.rfile.read(content_length).decode("utf-8")
            data = json.loads(body) if body else {}
        except Exception as e:
            self._send_json(400, {"ok": False, "error": f"Invalid JSON: {e}"})
            return

        if path == "/api/device/register":
            user_id = data.get("user_id")
            model = data.get("device_model") or data.get("model")
            if not user_id or not model:
                self._send_json(400, {"ok": False, "error": "Missing user_id or device_model"})
                return
            try:
                user_id = int(user_id)
            except (ValueError, TypeError):
                self._send_json(400, {"ok": False, "error": "user_id must be integer"})
                return

            with sqlite3.connect(DB_PATH) as conn:
                conn.execute("""
                    INSERT INTO user_devices (user_id, device_model, updated_at)
                    VALUES (?, ?, datetime('now'))
                    ON CONFLICT(user_id) DO UPDATE SET
                        device_model = excluded.device_model,
                        updated_at = datetime('now')
                """, (user_id, str(model)))
                conn.commit()
            print(f"[Register] user_id={user_id} -> {model}", flush=True)
            self._send_json(200, {"ok": True, "registered": {"user_id": user_id, "model": model}})
            return

        if path == "/api/device/lookup":
            user_ids = data.get("user_ids", [])
            if not isinstance(user_ids, list):
                self._send_json(400, {"ok": False, "error": "user_ids must be a list"})
                return

            clean_ids = []
            for uid in user_ids[:200]:
                try:
                    clean_ids.append(int(uid))
                except (ValueError, TypeError):
                    continue

            results_devices = {}
            results_badges = {}
            if clean_ids:
                placeholders = ",".join("?" * len(clean_ids))
                with sqlite3.connect(DB_PATH) as conn:
                    for uid, m in conn.execute(f"SELECT user_id, device_model FROM user_devices WHERE user_id IN ({placeholders})", clean_ids):
                        results_devices[str(uid)] = m
                    for uid, b_type, cap in conn.execute(f"SELECT user_id, badge_type, caption FROM user_status_badges WHERE user_id IN ({placeholders})", clean_ids):
                        results_badges[str(uid)] = {"type": b_type, "caption": cap or ""}
            self._send_json(200, {"ok": True, "devices": results_devices, "badges": results_badges})
            return

        if path == "/api/badge/set":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            user_id = data.get("user_id")
            badge = data.get("badge")
            caption = data.get("caption", "")
            if not user_id:
                self._send_json(400, {"ok": False, "error": "Missing user_id"})
                return
            try:
                user_id = int(user_id)
            except (ValueError, TypeError):
                self._send_json(400, {"ok": False, "error": "user_id must be integer"})
                return

            with sqlite3.connect(DB_PATH) as conn:
                if not badge or badge in ("none", "remove", "clear"):
                    conn.execute("DELETE FROM user_status_badges WHERE user_id = ?", (user_id,))
                    action = "removed"
                else:
                    conn.execute("""
                        INSERT INTO user_status_badges (user_id, badge_type, caption, updated_at)
                        VALUES (?, ?, ?, datetime('now'))
                        ON CONFLICT(user_id) DO UPDATE SET
                            badge_type = excluded.badge_type,
                            caption = excluded.caption,
                            updated_at = datetime('now')
                    """, (user_id, str(badge), str(caption) if caption else None))
                    action = "set"
                conn.commit()
            print(f"[Badge {action}] user_id={user_id} -> {badge}", flush=True)
            self._send_json(200, {"ok": True, "action": action, "user_id": user_id, "badge": badge, "caption": caption})
            return

        if path == "/api/version/set":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            v_name = data.get("version_name")
            v_code = data.get("version_code")
            d_url = data.get("download_url", DEFAULT_DOWNLOAD_URL)
            changelog = data.get("changelog", "")
            if not v_name or not v_code:
                self._send_json(400, {"ok": False, "error": "Missing version_name or version_code"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                conn.execute("""
                    INSERT INTO app_version (id, version_name, version_code, download_url, changelog, updated_at)
                    VALUES (1, ?, ?, ?, ?, datetime('now'))
                    ON CONFLICT(id) DO UPDATE SET
                        version_name = excluded.version_name,
                        version_code = excluded.version_code,
                        download_url = excluded.download_url,
                        changelog = excluded.changelog,
                        updated_at = datetime('now')
                """, (str(v_name), int(v_code), str(d_url), str(changelog)))
                conn.commit()
            print(f"[Version Set] {v_name} ({v_code})", flush=True)
            self._send_json(200, {"ok": True, "updated": {"version_name": v_name, "version_code": v_code}})
            return

        self._send_json(404, {"ok": False, "error": "Not found"})


def run_server():
    init_db()
    threading.Thread(target=github_sync_loop, name="github-ota-sync", daemon=True).start()
    httpd = ThreadingHTTPServer(("0.0.0.0", PORT), BadgeRequestHandler)
    print(f"NothingGram Backend API listening on 0.0.0.0:{PORT} (db={DB_PATH})", flush=True)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        httpd.server_close()


if __name__ == "__main__":
    run_server()
