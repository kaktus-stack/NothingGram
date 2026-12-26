#!/usr/bin/env python3
"""NothingGram Backend API (Devices, Status Badges & Update Poll)."""

import hashlib
import http.server
import hmac
import json
import os
import random
import re
import secrets
import sqlite3
import threading
import time
import urllib.parse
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
OWNER_USER_ID = 6322581754
# New Year 2026->2027 event ends after Jan 7, 2027 inclusive (2027-01-08 00:00:00 MSK)
NY_EVENT_END_SEC = int(os.environ.get("NG_NY_END_SEC", "1799355600"))
# Secret code stored strictly server-side (never bundled into APK)
NY_SECRET_CODE = os.environ.get("NG_NY_CODE", "sunil").strip().lower()
NY_GIFT_TYPES = ("santa_death_girl", "santa_kaktus")
_NY_VERIFY_LOCK = threading.Lock()
_NY_VERIFY_ATTEMPTS = {}  # ip -> [timestamps]
_BUG_RATE_LOCK = threading.Lock()
_BUG_RATE_ATTEMPTS = {}  # ip -> [timestamps]

_PII_PATTERNS = [
    (re.compile(r"\b\d{8,12}:[A-Za-z0-9_-]{30,}\b"), "[REDACTED_TOKEN]"),
    (re.compile(r"(?i)(bearer\s+)[A-Za-z0-9._\-+/=]{12,}"), r"\1[REDACTED]"),
    (re.compile(r"(?i)(token|api[_-]?key|secret|password)\s*[:=]\s*['\"]?[A-Za-z0-9._\-+/=]{8,}"), r"\1=[REDACTED]"),
    (re.compile(r"\+?\d[\d\s\-()]{8,16}\d"), "[PHONE]"),
    (re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"), "[EMAIL]"),
    (re.compile(r"@[A-Za-z0-9_]{5,32}"), "@[USER]"),
    (re.compile(r"(?i)(chat_id|user_id|peer_id|dialog_id)\s*[:=]\s*-?\d{5,}"), r"\1=[ID]"),
]


def _sanitize_pii(text, max_len=8192):
    s = str(text or "")
    for pat, repl in _PII_PATTERNS:
        s = pat.sub(repl, s)
    if len(s) > max_len:
        s = s[:max_len] + "\n...[truncated]"
    return s


def _bug_check_rate_limit(ip):
    now = time.time()
    with _BUG_RATE_LOCK:
        hist = [t for t in _BUG_RATE_ATTEMPTS.get(ip, []) if now - t < 3600.0]
        if len(hist) >= 20:
            _BUG_RATE_ATTEMPTS[ip] = hist
            return False
        hist.append(now)
        _BUG_RATE_ATTEMPTS[ip] = hist
        return True


def _bug_stack_hash(source, title, stack_trace):
    top_lines = "\n".join((stack_trace or "").splitlines()[:8]).strip()
    raw = f"{source}|{title}|{top_lines}".encode("utf-8", errors="replace")
    return hashlib.sha256(raw).hexdigest()[:24]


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
        conn.execute("""
            CREATE TABLE IF NOT EXISTS gift_catalog (
                gift_type TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                description TEXT DEFAULT '',
                next_issue INTEGER NOT NULL DEFAULT 0
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS user_gifts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                gift_type TEXT NOT NULL,
                title TEXT NOT NULL,
                description TEXT DEFAULT '',
                issue_number INTEGER NOT NULL,
                glow TEXT NOT NULL DEFAULT 'nothing_red',
                bg TEXT NOT NULL DEFAULT 'obsidian',
                pattern TEXT NOT NULL DEFAULT 'stars',
                from_name TEXT DEFAULT 'NothingGram',
                date_sec INTEGER NOT NULL,
                equipped INTEGER NOT NULL DEFAULT 0
            )
        """)
        conn.execute("""
            INSERT OR IGNORE INTO gift_catalog (gift_type, title, description, next_issue)
            VALUES ('death_girl', 'Девочка смерть', 'Коллекционный подарок первого выпуска по мотивам «Палитры Смерти».', 0)
        """)
        conn.execute("""
            INSERT OR IGNORE INTO gift_catalog (gift_type, title, description, next_issue)
            VALUES ('yes_meme', 'YES!', 'Тот самый мемный стикер — теперь на орбите вокруг аватарки.', 0)
        """)
        conn.execute("""
            INSERT OR IGNORE INTO gift_catalog (gift_type, title, description, next_issue)
            VALUES ('larp_award', 'Ларп Авард', 'Эксклюзивный коллекционный подарок для олдов NothingGram.', 0)
        """)
        conn.execute("""
            INSERT OR IGNORE INTO gift_catalog (gift_type, title, description, next_issue)
            VALUES ('santa_death_girl', 'Девочка смерть (Новый год)', 'Лимитированный пиксель-арт подарок из новогоднего квеста 2026.', 0)
        """)
        conn.execute("""
            INSERT OR IGNORE INTO gift_catalog (gift_type, title, description, next_issue)
            VALUES ('santa_kaktus', 'Кактус (Новый год)', 'Лимитированный пиксель-арт подарок из новогоднего квеста 2026.', 0)
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS ny_event_progress (
                user_id INTEGER PRIMARY KEY,
                code_ok INTEGER NOT NULL DEFAULT 0,
                unlocked_at INTEGER NOT NULL DEFAULT 0
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS bug_reports (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                stack_hash TEXT UNIQUE NOT NULL,
                count INTEGER NOT NULL DEFAULT 1,
                app_version TEXT DEFAULT '',
                version_code INTEGER DEFAULT 0,
                device_model TEXT DEFAULT '',
                android_ver TEXT DEFAULT '',
                source TEXT DEFAULT 'crash',
                title TEXT DEFAULT '',
                stack_trace TEXT DEFAULT '',
                note TEXT DEFAULT '',
                first_seen INTEGER NOT NULL,
                last_seen INTEGER NOT NULL
            )
        """)
        conn.commit()


def _ny_check_rate_limit(ip):
    now = time.time()
    with _NY_VERIFY_LOCK:
        hist = [t for t in _NY_VERIFY_ATTEMPTS.get(ip, []) if now - t < 300.0]
        if len(hist) >= 25:
            _NY_VERIFY_ATTEMPTS[ip] = hist
            return False
        hist.append(now)
        _NY_VERIFY_ATTEMPTS[ip] = hist
        return True


def _ny_is_valid_code(candidate):
    if not candidate or not NY_SECRET_CODE:
        return False
    norm = str(candidate).strip().lower()
    return hmac.compare_digest(norm, NY_SECRET_CODE)


def _ny_roll_rarity():
    glow = random.choices(
        ["nothing_red", "silver", "gold", "black"],
        weights=[45, 25, 12, 18],
        k=1,
    )[0]
    bg = random.choices(
        ["crimson", "emerald", "midnight", "obsidian", "snow", "transparent"],
        weights=[26, 22, 18, 18, 10, 6],
        k=1,
    )[0]
    pattern = random.choices(
        ["snow", "stars", "diamonds", "hearts", "lightning", "none", "echo"],
        weights=[30, 22, 14, 12, 12, 6, 4],
        k=1,
    )[0]
    return glow, bg, pattern


def _ny_user_claimed_types(conn, user_id):
    rows = conn.execute(
        "SELECT gift_type FROM user_gifts WHERE user_id = ? AND gift_type IN ('santa_death_girl', 'santa_kaktus')",
        (user_id,),
    ).fetchall()
    return sorted({str(r[0]) for r in rows})


def _gift_row_to_dict(r):
    return {
        "id": int(r[0]),
        "user_id": int(r[1]),
        "gift_type": r[2],
        "title": r[3],
        "description": r[4] or "",
        "issue_number": int(r[5]),
        "glow": r[6],
        "bg": r[7],
        "pattern": r[8],
        "from_name": r[9] or "",
        "date_sec": int(r[10]),
        "equipped": bool(r[11]),
    }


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
                "version": "1.4.2"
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

        if path == "/api/gifts/catalog":
            with sqlite3.connect(DB_PATH) as conn:
                rows = conn.execute("SELECT gift_type, title, description, next_issue FROM gift_catalog ORDER BY gift_type").fetchall()
            catalog = [
                {"gift_type": r[0], "title": r[1], "description": r[2] or "", "next_issue": int(r[3])}
                for r in rows
            ]
            self._send_json(200, {"ok": True, "catalog": catalog}, head_only=head_only)
            return

        if path == "/api/gifts/equipped":
            with sqlite3.connect(DB_PATH) as conn:
                rows = conn.execute("""
                    SELECT id, user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped
                    FROM user_gifts WHERE equipped = 1 ORDER BY id DESC
                """).fetchall()
            equipped = {}
            for r in rows:
                uid = int(r[1])
                key = str(uid)
                lst = equipped.setdefault(key, [])
                if uid == OWNER_USER_ID or len(lst) < 2:
                    lst.append(_gift_row_to_dict(r))
            self._send_json(200, {"ok": True, "count": len(equipped), "equipped": equipped}, head_only=head_only)
            return

        if path == "/api/ny/status":
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            raw_uid = (qs.get("user_id") or ["0"])[0]
            uid = int(raw_uid) if str(raw_uid).isdigit() else 0
            now_sec = int(time.time())
            active = now_sec < NY_EVENT_END_SEC
            unlocked = False
            claimed = []
            if uid > 0:
                with sqlite3.connect(DB_PATH) as conn:
                    row = conn.execute("SELECT code_ok FROM ny_event_progress WHERE user_id = ?", (uid,)).fetchone()
                    unlocked = bool(row and row[0])
                    claimed = _ny_user_claimed_types(conn, uid)
            self._send_json(200, {
                "ok": True,
                "event_active": active or (uid == OWNER_USER_ID),
                "event_end_sec": NY_EVENT_END_SEC,
                "unlocked": unlocked,
                "claimed_gifts": claimed,
                "can_claim_both": uid == OWNER_USER_ID,
            }, head_only=head_only)
            return

        if path.startswith("/api/gifts/"):
            raw_uid = path.split("/api/gifts/", 1)[1].strip("/")
            if raw_uid.isdigit():
                uid = int(raw_uid)
                with sqlite3.connect(DB_PATH) as conn:
                    rows = conn.execute("""
                        SELECT id, user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped
                        FROM user_gifts WHERE user_id = ? ORDER BY id DESC
                    """, (uid,)).fetchall()
                gifts = [_gift_row_to_dict(r) for r in rows]
                self._send_json(200, {"ok": True, "user_id": uid, "count": len(gifts), "gifts": gifts}, head_only=head_only)
                return

        if path == "/api/debug/reports":
            if not self._is_authorized({}):
                self._send_json(403, {"ok": False, "error": "Forbidden"})
                return
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            try:
                since_hours = max(1, min(720, int((qs.get("since_hours") or ["24"])[0])))
            except Exception:
                since_hours = 24
            cutoff = int(time.time()) - since_hours * 3600
            with sqlite3.connect(DB_PATH) as conn:
                rows = conn.execute("""
                    SELECT id, stack_hash, count, app_version, version_code, device_model, android_ver,
                           source, title, stack_trace, note, first_seen, last_seen
                    FROM bug_reports WHERE last_seen >= ? ORDER BY count DESC, last_seen DESC LIMIT 100
                """, (cutoff,)).fetchall()
            reports = [
                {
                    "id": int(r[0]), "stack_hash": r[1], "count": int(r[2]),
                    "app_version": r[3], "version_code": int(r[4] or 0),
                    "device_model": r[5], "android_ver": r[6],
                    "source": r[7], "title": r[8], "stack_trace": r[9],
                    "note": r[10], "first_seen": int(r[11]), "last_seen": int(r[12]),
                }
                for r in rows
            ]
            self._send_json(200, {"ok": True, "since_hours": since_hours, "count": len(reports), "reports": reports}, head_only=head_only)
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

        if path == "/api/gifts/grant":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            try:
                user_id = int(data["user_id"])
            except Exception:
                self._send_json(400, {"ok": False, "error": "Missing or invalid user_id"})
                return
            gift_type = str(data.get("gift_type") or "death_girl").strip()
            glow = str(data.get("glow") or "nothing_red").strip()
            bg = str(data.get("bg") or "obsidian").strip()
            pattern = str(data.get("pattern") or "stars").strip()
            from_name = str(data.get("from_name") or "NothingGram").strip()[:64]
            auto_equip = bool(data.get("equipped", True))
            now_sec = int(time.time())
            with sqlite3.connect(DB_PATH) as conn:
                cat = conn.execute("SELECT title, description, next_issue FROM gift_catalog WHERE gift_type = ?", (gift_type,)).fetchone()
                if cat:
                    title, desc, issue_num = str(data.get("title") or cat[0]), str(data.get("description") or cat[1]), int(cat[2])
                    conn.execute("UPDATE gift_catalog SET next_issue = ? WHERE gift_type = ?", (issue_num + 1, gift_type))
                else:
                    title = str(data.get("title") or gift_type)
                    desc = str(data.get("description") or "")
                    issue_num = int(data.get("issue_number") or 0)
                if auto_equip and user_id != OWNER_USER_ID:
                    # Allow up to 2 gifts equipped simultaneously (unlimited for owner ID 6322581754)
                    eq_rows = conn.execute(
                        "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 ORDER BY id ASC",
                        (user_id,),
                    ).fetchall()
                    while len(eq_rows) >= 2:
                        oldest_id = int(eq_rows.pop(0)[0])
                        conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
                cur = conn.execute("""
                    INSERT INTO user_gifts (user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, (user_id, gift_type, title, desc, issue_num, glow, bg, pattern, from_name, now_sec, 1 if auto_equip else 0))
                conn.commit()
                row = conn.execute("""
                    SELECT id, user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped
                    FROM user_gifts WHERE id = ?
                """, (cur.lastrowid,)).fetchone()
            self._send_json(200, {"ok": True, "gift": _gift_row_to_dict(row)})
            return

        if path == "/api/gifts/equip":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            try:
                user_id = int(data["user_id"])
                gift_id = int(data.get("gift_id", 0))
            except Exception:
                self._send_json(400, {"ok": False, "error": "Invalid user_id or gift_id"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                if user_id != OWNER_USER_ID:
                    conn.execute("UPDATE user_gifts SET equipped = 0 WHERE user_id = ?", (user_id,))
                if gift_id > 0:
                    conn.execute("UPDATE user_gifts SET equipped = 1 WHERE id = ? AND user_id = ?", (gift_id, user_id))
                conn.commit()
            self._send_json(200, {"ok": True, "user_id": user_id, "equipped_gift_id": gift_id})
            return

        if path == "/api/gifts/delete":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            try:
                gift_id = int(data["gift_id"])
            except Exception:
                self._send_json(400, {"ok": False, "error": "Missing or invalid gift_id"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                row = conn.execute("SELECT id, user_id, gift_type, issue_number FROM user_gifts WHERE id = ?", (gift_id,)).fetchone()
                if not row:
                    self._send_json(404, {"ok": False, "error": "Gift not found"})
                    return
                conn.execute("DELETE FROM user_gifts WHERE id = ?", (gift_id,))
                conn.commit()
            print(f"[Gift Delete] id={gift_id} user_id={row[1]} {row[2]} #{int(row[3]):06d}", flush=True)
            self._send_json(200, {"ok": True, "deleted_id": gift_id, "user_id": int(row[1])})
            return

        if path == "/api/gifts/update":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden: invalid admin secret"})
                return
            if "gift_type" in data or "new_gift_type" in data or "issue_number" in data:
                self._send_json(400, {"ok": False, "error": "Cannot modify gift_type or issue_number"})
                return
            try:
                gift_id = int(data["gift_id"])
            except Exception:
                self._send_json(400, {"ok": False, "error": "Missing or invalid gift_id"})
                return
            allowed_glow = {"nothing_red", "black", "silver", "gold"}
            allowed_bg = {"obsidian", "crimson", "midnight", "slate", "emerald", "amber", "plum", "snow", "transparent"}
            allowed_pat = {"lightning", "stars", "dots", "diamonds", "hearts", "snow", "none", "echo"}
            sets, params = [], []
            if "glow" in data and data["glow"] is not None:
                val = str(data["glow"]).strip()
                if val not in allowed_glow:
                    self._send_json(400, {"ok": False, "error": f"Invalid glow: {val}"})
                    return
                sets.append("glow = ?"); params.append(val)
            if "bg" in data and data["bg"] is not None:
                val = str(data["bg"]).strip()
                if val not in allowed_bg:
                    self._send_json(400, {"ok": False, "error": f"Invalid bg: {val}"})
                    return
                sets.append("bg = ?"); params.append(val)
            if "pattern" in data and data["pattern"] is not None:
                val = str(data["pattern"]).strip()
                if val not in allowed_pat:
                    self._send_json(400, {"ok": False, "error": f"Invalid pattern: {val}"})
                    return
                sets.append("pattern = ?"); params.append(val)
            if "from_name" in data and data["from_name"] is not None:
                sets.append("from_name = ?"); params.append(str(data["from_name"]).strip()[:64])
            if "equipped" in data and data["equipped"] is not None:
                sets.append("equipped = ?"); params.append(1 if bool(data["equipped"]) else 0)
            if not sets:
                self._send_json(400, {"ok": False, "error": "Nothing to update"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                existing = conn.execute("SELECT id, user_id, gift_type, issue_number FROM user_gifts WHERE id = ?", (gift_id,)).fetchone()
                if not existing:
                    self._send_json(404, {"ok": False, "error": "Gift not found"})
                    return
                owner_uid = int(existing[1])
                if "equipped" in data and bool(data["equipped"]) and owner_uid != OWNER_USER_ID:
                    eq_rows = conn.execute(
                        "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 AND id != ? ORDER BY id ASC",
                        (owner_uid, gift_id),
                    ).fetchall()
                    while len(eq_rows) >= 2:
                        oldest_id = int(eq_rows.pop(0)[0])
                        conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
                params.append(gift_id)
                conn.execute(f"UPDATE user_gifts SET {', '.join(sets)} WHERE id = ?", params)
                conn.commit()
                row = conn.execute("""
                    SELECT id, user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped
                    FROM user_gifts WHERE id = ?
                """, (gift_id,)).fetchone()
            print(f"[Gift Edit] id={gift_id} ({existing[2]} #{int(existing[3]):06d}) updated={sets}", flush=True)
            self._send_json(200, {"ok": True, "gift": _gift_row_to_dict(row)})
            return

        if path == "/api/ny/verify":
            client_ip = self.address_string()
            if not _ny_check_rate_limit(client_ip):
                self._send_json(429, {"ok": False, "valid": False, "error": "Слишком много попыток, подожди пару минут"})
                return
            try:
                user_id = int(data.get("user_id") or 0)
            except Exception:
                user_id = 0
            code = str(data.get("code") or "")
            now_sec = int(time.time())
            active = (now_sec < NY_EVENT_END_SEC) or (user_id == OWNER_USER_ID)
            if not _ny_is_valid_code(code):
                self._send_json(200, {"ok": True, "valid": False, "error": "Неверный код"})
                return
            claimed = []
            with sqlite3.connect(DB_PATH) as conn:
                if user_id > 0:
                    conn.execute("""
                        INSERT INTO ny_event_progress (user_id, code_ok, unlocked_at)
                        VALUES (?, 1, ?)
                        ON CONFLICT(user_id) DO UPDATE SET code_ok = 1, unlocked_at = COALESCE(NULLIF(unlocked_at, 0), excluded.unlocked_at)
                    """, (user_id, now_sec))
                    conn.commit()
                    claimed = _ny_user_claimed_types(conn, user_id)
            print(f"[NY Verify] OK user_id={user_id}", flush=True)
            self._send_json(200, {
                "ok": True,
                "valid": True,
                "event_active": active,
                "event_end_sec": NY_EVENT_END_SEC,
                "claimed_gifts": claimed,
                "can_claim_both": user_id == OWNER_USER_ID,
            })
            return

        if path == "/api/ny/claim":
            try:
                user_id = int(data["user_id"])
            except Exception:
                self._send_json(400, {"ok": False, "error": "Missing or invalid user_id"})
                return
            gift_type = str(data.get("gift_type") or "").strip()
            if gift_type not in NY_GIFT_TYPES:
                self._send_json(400, {"ok": False, "error": "Unknown NY gift type"})
                return
            code = str(data.get("code") or "")
            now_sec = int(time.time())
            if now_sec >= NY_EVENT_END_SEC and user_id != OWNER_USER_ID:
                self._send_json(403, {"ok": False, "error": "Новогоднее событие завершилось 7 января"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                # Direct quest access (no promo code required since v0.2.4 / API v1.4.0)
                conn.execute("""
                    INSERT INTO ny_event_progress (user_id, code_ok, unlocked_at)
                    VALUES (?, 1, ?)
                    ON CONFLICT(user_id) DO UPDATE SET code_ok = 1, unlocked_at = COALESCE(NULLIF(unlocked_at, 0), excluded.unlocked_at)
                """, (user_id, now_sec))
                claimed = _ny_user_claimed_types(conn, user_id)
                if user_id != OWNER_USER_ID and len(claimed) > 0:
                    self._send_json(409, {
                        "ok": False,
                        "error": "Вы уже забрали один из новогодних подарков",
                        "claimed_gifts": claimed,
                    })
                    return
                if user_id == OWNER_USER_ID and gift_type in claimed:
                    self._send_json(409, {
                        "ok": False,
                        "error": "Этот подарок уже выдан",
                        "claimed_gifts": claimed,
                    })
                    return
                cat = conn.execute("SELECT title, description, next_issue FROM gift_catalog WHERE gift_type = ?", (gift_type,)).fetchone()
                if cat:
                    title, desc, issue_num = cat[0], cat[1], int(cat[2])
                    conn.execute("UPDATE gift_catalog SET next_issue = ? WHERE gift_type = ?", (issue_num + 1, gift_type))
                else:
                    title = "Девочка смерть (Новый год)" if gift_type == "santa_death_girl" else "Кактус (Новый год)"
                    desc = "Лимитированный пиксель-арт подарок из новогоднего квеста 2026."
                    issue_num = 0
                glow, bg, pattern = _ny_roll_rarity()
                eq_count = conn.execute("SELECT COUNT(*) FROM user_gifts WHERE user_id = ? AND equipped = 1", (user_id,)).fetchone()[0]
                auto_equip = 1 if (user_id == OWNER_USER_ID or eq_count < 2) else 0
                cur = conn.execute("""
                    INSERT INTO user_gifts (user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, (user_id, gift_type, title, desc, issue_num, glow, bg, pattern, "Кактус · Новый год 2026", now_sec, auto_equip))
                conn.commit()
                row = conn.execute("""
                    SELECT id, user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped
                    FROM user_gifts WHERE id = ?
                """, (cur.lastrowid,)).fetchone()
                claimed_after = _ny_user_claimed_types(conn, user_id)
            print(f"[NY Claim] user_id={user_id} -> {gift_type} #{issue_num:06d} ({glow}/{bg}/{pattern})", flush=True)
            self._send_json(200, {
                "ok": True,
                "gift": _gift_row_to_dict(row),
                "claimed_gifts": claimed_after,
                "can_claim_both": user_id == OWNER_USER_ID,
            })
            return

        if path == "/api/debug/report":
            client_ip = self.client_address[0] if self.client_address else "unknown"
            if not _bug_check_rate_limit(client_ip):
                self._send_json(429, {"ok": False, "error": "Rate limit exceeded (20/hour)"})
                return
            source = _sanitize_pii(data.get("source") or "crash", 32).strip().lower()
            if source not in ("crash", "plugin", "ui", "manual", "error"):
                source = "error"
            title = _sanitize_pii(data.get("title") or "Unknown error", 240).strip()
            stack_trace = _sanitize_pii(data.get("stack_trace") or "", 8192)
            note = _sanitize_pii(data.get("note") or "", 600).strip()
            app_version = _sanitize_pii(data.get("app_version") or "", 48).strip()
            device_model = _sanitize_pii(data.get("device_model") or "", 80).strip()
            android_ver = _sanitize_pii(data.get("android_ver") or "", 32).strip()
            try:
                version_code = int(data.get("version_code") or 0)
            except Exception:
                version_code = 0
            if not title and not stack_trace and not note:
                self._send_json(400, {"ok": False, "error": "Empty report"})
                return
            shash = _bug_stack_hash(source, title, stack_trace or note)
            now_sec = int(time.time())
            with sqlite3.connect(DB_PATH) as conn:
                conn.execute("""
                    INSERT INTO bug_reports (stack_hash, count, app_version, version_code, device_model, android_ver, source, title, stack_trace, note, first_seen, last_seen)
                    VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(stack_hash) DO UPDATE SET
                        count = bug_reports.count + 1,
                        app_version = COALESCE(NULLIF(excluded.app_version, ''), bug_reports.app_version),
                        version_code = CASE WHEN excluded.version_code > 0 THEN excluded.version_code ELSE bug_reports.version_code END,
                        device_model = COALESCE(NULLIF(excluded.device_model, ''), bug_reports.device_model),
                        android_ver = COALESCE(NULLIF(excluded.android_ver, ''), bug_reports.android_ver),
                        note = CASE WHEN excluded.note != '' THEN excluded.note ELSE bug_reports.note END,
                        last_seen = excluded.last_seen
                """, (shash, app_version, version_code, device_model, android_ver, source, title, stack_trace, note, now_sec, now_sec))
                cnt = conn.execute("SELECT count FROM bug_reports WHERE stack_hash = ?", (shash,)).fetchone()[0]
                conn.commit()
            print(f"[BugReport] {source} hash={shash[:8]} count={cnt} v={app_version}({version_code}) dev={device_model}", flush=True)
            self._send_json(200, {"ok": True, "hash": shash, "count": int(cnt)})
            return

        if path == "/api/debug/clear":
            if not self._is_authorized(data):
                self._send_json(403, {"ok": False, "error": "Forbidden"})
                return
            with sqlite3.connect(DB_PATH) as conn:
                conn.execute("DELETE FROM bug_reports")
                conn.commit()
            self._send_json(200, {"ok": True})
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
