#!/usr/bin/env python3
"""NothingGram lightweight Telegram Bot (Giveaways + Admin Self-Update).

Pure Python stdlib (no pip packages required).
Shares SQLite database (`nothinggram_badges.db`) with `nothinggram_badge_server.py`
so Supporter Badges and NothingGram Gifts can plug directly into the same DB.

Configuration (environment variables OR files next to this script):
  - NG_BOT_TOKEN  or .bot_token   (required)
  - NG_ADMIN_ID   or .admin_id    (numeric Telegram user ID, comma-separated allowed)
  - NG_DB_PATH                    (default: ./nothinggram_badges.db)

Self-update (Variant 1 — Telegram Document only from ADMIN_ID in private chat):
  1. Admin sends updated `nothinggram_bot.py` as a document in PM to the bot.
  2. Bot validates size, syntax (`py_compile`), and entrypoint markers.
  3. Bot asks for explicit button confirmation showing SHA-256 & byte size.
  4. On confirm: saves `.bak`, atomically replaces script, writes `.update_notify`,
     and exits with code 42 so `runner.py` restarts it with a 15s auto-rollback window.
"""

import hashlib
import html
import json
import os
import py_compile
import re
import secrets
import shlex
import shutil
import signal
import sqlite3
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

BOT_VERSION = "1.5.1"
DEFAULT_TESTER_IDS = (5870969982,)
DIGEST_HOUR_MSK = 21  # daily bug report digest at 21:00 UTC+3
RESTART_EXIT_CODE = 42
API_PORT = int(os.environ.get("NG_PORT", "3000"))

ALLOWED_UPDATE_FILES = {
    "nothinggram_bot.py": {
        "markers": ("def main(", 'if __name__ == "__main__"'),
        "restart": "bot",
    },
    "nothinggram_badge_server.py": {
        "markers": ("class BadgeRequestHandler", 'if __name__ == "__main__"'),
        "restart": "api",
    },
    "runner.py": {
        "markers": ("def main(", 'if __name__ == "__main__"'),
        "restart": "none",
    },
}

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
SCRIPT_PATH = os.path.abspath(__file__)
BAK_PATH = SCRIPT_PATH + ".bak"
STAGING_PATH = SCRIPT_PATH + ".new"
UPDATE_NOTIFY_FILE = os.path.join(BASE_DIR, ".update_notify")
ROLLBACK_FLAG_FILE = os.path.join(BASE_DIR, ".rollback_notice")

TOKEN_FILE = os.path.join(BASE_DIR, ".bot_token")
ADMIN_FILE = os.path.join(BASE_DIR, ".admin_id")
DB_PATH = os.environ.get("NG_DB_PATH", os.path.join(BASE_DIR, "nothinggram_badges.db"))

MAX_UPDATE_BYTES = 512 * 1024
MIN_UPDATE_BYTES = 512
MAX_NGF_BYTES = 256 * 1024
MAX_NGF_OPS = 500
POLL_TIMEOUT_SEC = 30
START_TIME = time.time()

# In-memory admin wizard & staged update / NGF script confirmation state
ADMIN_STATES = {}      # admin_id -> {"step": str, "data": dict}
PENDING_UPDATES = {}   # admin_id -> {"sha256": str, "size": int, "filename": str}
PENDING_NGF = {}       # admin_id -> parsed NGF batch dict

BOT_USERNAME = ""
RNG = secrets.SystemRandom()


# ---------------------------------------------------------------------------
# Config helpers (no secrets hardcoded or printed)
# ---------------------------------------------------------------------------

def _read_secret_file(path):
    if not os.path.exists(path):
        return ""
    try:
        with open(path, "r", encoding="utf-8") as f:
            return f.read().strip()
    except OSError:
        return ""


def load_bot_token():
    tok = os.environ.get("NG_BOT_TOKEN", "").strip()
    return tok or _read_secret_file(TOKEN_FILE)


def load_admin_ids():
    raw = os.environ.get("NG_ADMIN_ID", "").strip() or _read_secret_file(ADMIN_FILE)
    ids = set()
    for part in re.split(r"[,\s;]+", raw):
        part = part.strip()
        if part.isdigit():
            ids.add(int(part))
    return ids


BOT_TOKEN = ""
ADMIN_IDS = set()


def is_admin(user_id):
    return int(user_id) in ADMIN_IDS


# ---------------------------------------------------------------------------
# Minimal Telegram Bot API wrapper (stdlib urllib)
# ---------------------------------------------------------------------------

def tg_api(method, payload=None, timeout=40):
    url = f"https://api.telegram.org/bot{BOT_TOKEN}/{method}"
    data = None
    headers = {"User-Agent": f"NothingGramBot/{BOT_VERSION}"}
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method="POST" if data else "GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="ignore")
        try:
            return json.loads(raw)
        except Exception:
            return {"ok": False, "error_code": e.code, "description": raw[:200]}
    except Exception as e:
        return {"ok": False, "description": str(e)}


def tg_download_file(file_id, max_bytes=MAX_UPDATE_BYTES):
    info = tg_api("getFile", {"file_id": file_id}, timeout=20)
    if not info.get("ok"):
        return None, f"getFile error: {info.get('description', 'unknown')}"
    file_info = info.get("result") or {}
    file_size = int(file_info.get("file_size") or 0)
    if file_size > max_bytes:
        return None, f"Файл слишком большой ({file_size} байт, лимит {max_bytes})."
    file_path = file_info.get("file_path", "")
    if not file_path:
        return None, "Пустой file_path от Telegram."
    url = f"https://api.telegram.org/file/bot{BOT_TOKEN}/{file_path}"
    try:
        with urllib.request.urlopen(url, timeout=30) as resp:
            data = resp.read(max_bytes + 1)
        if len(data) > max_bytes:
            return None, f"Файл превышает лимит {max_bytes} байт."
        return data, None
    except Exception as e:
        return None, str(e)


def send_message(chat_id, text, reply_markup=None, disable_preview=True):
    payload = {
        "chat_id": chat_id,
        "text": text,
        "parse_mode": "HTML",
        "disable_web_page_preview": disable_preview,
    }
    if reply_markup:
        payload["reply_markup"] = reply_markup
    return tg_api("sendMessage", payload, timeout=20)


def edit_message(chat_id, message_id, text, reply_markup=None, disable_preview=True):
    payload = {
        "chat_id": chat_id,
        "message_id": message_id,
        "text": text,
        "parse_mode": "HTML",
        "disable_web_page_preview": disable_preview,
    }
    if reply_markup:
        payload["reply_markup"] = reply_markup
    res = tg_api("editMessageText", payload, timeout=20)
    if not res.get("ok") and "message is not modified" in str(res.get("description", "")).lower():
        return {"ok": True}
    return res


def answer_callback(callback_id, text="", show_alert=False):
    return tg_api("answerCallbackQuery", {
        "callback_query_id": callback_id,
        "text": text[:200],
        "show_alert": bool(show_alert),
    }, timeout=15)


def kb(rows):
    return {"inline_keyboard": rows}


def btn(text, callback_data=None, url=None):
    obj = {"text": text}
    if url:
        obj["url"] = url
    elif callback_data is not None:
        obj["callback_data"] = callback_data
    return obj


# ---------------------------------------------------------------------------
# SQLite storage (shared with nothinggram_badge_server.py)
# ---------------------------------------------------------------------------

def get_conn():
    conn = sqlite3.connect(DB_PATH, timeout=15)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with get_conn() as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS bot_giveaways (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT UNIQUE NOT NULL,
                title TEXT NOT NULL,
                description TEXT DEFAULT '',
                winners_count INTEGER NOT NULL DEFAULT 1,
                required_channels TEXT DEFAULT '[]',
                status TEXT NOT NULL DEFAULT 'active',
                created_by INTEGER NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                ended_at TIMESTAMP
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS bot_giveaway_entries (
                giveaway_id INTEGER NOT NULL,
                user_id INTEGER NOT NULL,
                username TEXT DEFAULT '',
                first_name TEXT DEFAULT '',
                joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (giveaway_id, user_id)
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS bot_giveaway_winners (
                giveaway_id INTEGER NOT NULL,
                user_id INTEGER NOT NULL,
                username TEXT DEFAULT '',
                first_name TEXT DEFAULT '',
                rank INTEGER NOT NULL,
                PRIMARY KEY (giveaway_id, user_id)
            )
        """)
        # Future Phase 2 tables shared with nothinggram_badge_server.py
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
            CREATE TABLE IF NOT EXISTS user_status_badges (
                user_id INTEGER PRIMARY KEY,
                badge_type TEXT NOT NULL,
                caption TEXT,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS ngf_applied_batches (
                once_key TEXT PRIMARY KEY,
                filename TEXT DEFAULT '',
                ops_count INTEGER NOT NULL DEFAULT 0,
                applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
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
        conn.execute("""
            CREATE TABLE IF NOT EXISTS testers (
                user_id INTEGER PRIMARY KEY,
                note TEXT DEFAULT '',
                added_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS bot_kv (
                key TEXT PRIMARY KEY,
                val TEXT DEFAULT ''
            )
        """)
        for tid in DEFAULT_TESTER_IDS:
            conn.execute("INSERT OR IGNORE INTO testers (user_id, note) VALUES (?, 'beta tester')", (int(tid),))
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
        conn.commit()


def grant_gift_db(user_id, gift_type, glow, bg, pattern, from_name="NothingGram", equip=True):
    now_sec = int(time.time())
    with get_conn() as conn:
        cat = conn.execute("SELECT title, description, next_issue FROM gift_catalog WHERE gift_type = ?", (gift_type,)).fetchone()
        if cat:
            title, desc, issue_num = cat["title"], cat["description"] or "", int(cat["next_issue"])
            conn.execute("UPDATE gift_catalog SET next_issue = ? WHERE gift_type = ?", (issue_num + 1, gift_type))
        else:
            title, desc, issue_num = gift_type, "", 0
        if equip and int(user_id) != 6322581754:
            eq_rows = conn.execute(
                "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 ORDER BY id ASC",
                (int(user_id),),
            ).fetchall()
            while len(eq_rows) >= 2:
                oldest_id = int(eq_rows.pop(0)["id"])
                conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
        cur = conn.execute("""
            INSERT INTO user_gifts (user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (int(user_id), gift_type, title, desc, issue_num, glow, bg, pattern, from_name, now_sec, 1 if equip else 0))
        conn.commit()
        return cur.lastrowid, title, issue_num


def list_recent_gifts(limit=12):
    with get_conn() as conn:
        return conn.execute("SELECT * FROM user_gifts ORDER BY id DESC LIMIT ?", (int(limit),)).fetchall()


def list_user_gifts_db(user_id):
    with get_conn() as conn:
        return conn.execute(
            "SELECT * FROM user_gifts WHERE user_id = ? ORDER BY equipped DESC, id DESC",
            (int(user_id),),
        ).fetchall()


def get_gift_by_id_db(gift_id):
    with get_conn() as conn:
        return conn.execute("SELECT * FROM user_gifts WHERE id = ?", (int(gift_id),)).fetchone()


def list_catalog_db():
    with get_conn() as conn:
        return conn.execute("SELECT gift_type, title, description, next_issue FROM gift_catalog ORDER BY gift_type").fetchall()


def delete_gift_db(gift_id):
    with get_conn() as conn:
        row = conn.execute("SELECT * FROM user_gifts WHERE id = ?", (int(gift_id),)).fetchone()
        if not row:
            return None
        conn.execute("DELETE FROM user_gifts WHERE id = ?", (int(gift_id),))
        conn.commit()
        return row


ALLOWED_GLOW = ("nothing_red", "black", "silver", "gold")
ALLOWED_BG = ("obsidian", "crimson", "midnight", "slate", "emerald", "amber", "plum", "snow", "transparent")
ALLOWED_PAT = ("lightning", "stars", "dots", "diamonds", "hearts", "snow", "none", "echo")


def update_gift_attrs_db(gift_id, glow=None, bg=None, pattern=None, from_name=None, equipped=None):
    """Updates gift customization fields only. Strictly NEVER modifies gift_type or issue_number."""
    with get_conn() as conn:
        existing = conn.execute("SELECT * FROM user_gifts WHERE id = ?", (int(gift_id),)).fetchone()
        if not existing:
            return None, "Подарок не найден."
        sets, params = [], []
        if glow is not None:
            if glow not in ALLOWED_GLOW:
                return None, f"Неизвестное свечение: {glow}"
            sets.append("glow = ?"); params.append(glow)
        if bg is not None:
            if bg not in ALLOWED_BG:
                return None, f"Неизвестный фон: {bg}"
            sets.append("bg = ?"); params.append(bg)
        if pattern is not None:
            if pattern not in ALLOWED_PAT:
                return None, f"Неизвестный узор: {pattern}"
            sets.append("pattern = ?"); params.append(pattern)
        if from_name is not None:
            sets.append("from_name = ?"); params.append(str(from_name).strip()[:64])
        if equipped is not None:
            eq_int = 1 if equipped else 0
            owner_uid = int(existing["user_id"])
            if eq_int == 1 and owner_uid != 6322581754:
                eq_rows = conn.execute(
                    "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 AND id != ? ORDER BY id ASC",
                    (owner_uid, int(gift_id)),
                ).fetchall()
                while len(eq_rows) >= 2:
                    oldest_id = int(eq_rows.pop(0)["id"])
                    conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
            sets.append("equipped = ?"); params.append(eq_int)
        if not sets:
            return existing, None
        params.append(int(gift_id))
        conn.execute(f"UPDATE user_gifts SET {', '.join(sets)} WHERE id = ?", params)
        conn.commit()
        updated = conn.execute("SELECT * FROM user_gifts WHERE id = ?", (int(gift_id),)).fetchone()
        return updated, None


def render_user_gifts_menu(target_uid):
    items = list_user_gifts_db(target_uid)
    lines = [f"● <b>ПОДАРКИ ПОЛЬЗОВАТЕЛЯ</b> <code>{int(target_uid)}</code>\n"]
    rows = []
    if items:
        lines.append("Нажми на подарок, чтобы настроить свечение/фон/узор/подпись или удалить:")
        for r in items[:20]:
            eq_mark = "★ " if r["equipped"] else ""
            serial = f"#{int(r['issue_number']):06d}"
            lines.append(
                f"• {eq_mark}<code>{serial}</code> {html.escape(r['title'])} "
                f"({html.escape(r['glow'])}/{html.escape(r['bg'])}/{html.escape(r['pattern'])})"
            )
            rows.append([btn(f"{eq_mark}{serial} · {r['title'][:22]}", callback_data=f"adm_gift_view:{int(r['id'])}")])
    else:
        lines.append("<i>На этом аккаунте пока нет подарков.</i>")
    rows.append([btn("← К подаркам", callback_data="adm_gifts"), btn("Панель", callback_data="adm_home")])
    return "\n".join(lines), kb(rows)


def render_gift_detail(gift_id):
    r = get_gift_by_id_db(gift_id)
    if not r:
        return "● Подарок не найден или уже удалён.", kb([[btn("← К подаркам", callback_data="adm_gifts")]])
    serial = f"#{int(r['issue_number']):06d}"
    text = (
        f"● <b>ПОДАРОК</b> <code>{serial}</code> (ID <code>{int(r['id'])}</code>)\n\n"
        f"• Владелец: <code>{int(r['user_id'])}</code>\n"
        f"• Подарок: <b>{html.escape(r['title'])}</b> <code>({html.escape(r['gift_type'])})</code> <i>(фиксирован)</i>\n"
        f"• Номер выпуска: <code>{serial}</code> <i>(фиксирован)</i>\n"
        f"• Свечение: <code>{html.escape(r['glow'])}</code>\n"
        f"• Фон: <code>{html.escape(r['bg'])}</code>\n"
        f"• Узор: <code>{html.escape(r['pattern'])}</code>\n"
        f"• От кого: <code>{html.escape(r['from_name'] or 'NothingGram')}</code>\n"
        f"• На орбите: <code>{'да' if r['equipped'] else 'нет'}</code>"
    )
    markup = kb([
        [btn("● Настроить подарок", callback_data=f"adm_gift_edit:{int(r['id'])}")],
        [btn("● Удалить подарок", callback_data=f"adm_gift_del_ask:{int(r['id'])}")],
        [btn("← К подаркам юзера", callback_data=f"adm_gift_user:{int(r['user_id'])}"), btn("К подаркам", callback_data="adm_gifts")],
    ])
    return text, markup


def render_gift_edit_menu(gift_id):
    r = get_gift_by_id_db(gift_id)
    if not r:
        return "● Подарок не найден или уже удалён.", kb([[btn("← К подаркам", callback_data="adm_gifts")]])
    serial = f"#{int(r['issue_number']):06d}"
    eq_txt = "Снять с орбиты" if r["equipped"] else "Надеть на орбиту"
    text = (
        f"● <b>НАСТРОЙКА ПОДАРКА</b>\n"
        f"<b>{html.escape(r['title'])}</b> <code>{serial}</code>\n\n"
        f"• Свечение: <code>{html.escape(r['glow'])}</code>\n"
        f"• Фон: <code>{html.escape(r['bg'])}</code>\n"
        f"• Узор: <code>{html.escape(r['pattern'])}</code>\n"
        f"• От кого: <code>{html.escape(r['from_name'] or 'NothingGram')}</code>\n"
        f"• На орбите: <code>{'да' if r['equipped'] else 'нет'}</code>\n\n"
        "<i>Тип подарка и номер выпуска изменить нельзя.</i>"
    )
    markup = kb([
        [btn("Свечение", callback_data=f"adm_ge_glow:{int(r['id'])}"), btn("Фон", callback_data=f"adm_ge_bg:{int(r['id'])}")],
        [btn("Узор", callback_data=f"adm_ge_pat:{int(r['id'])}"), btn("От кого", callback_data=f"adm_ge_from:{int(r['id'])}")],
        [btn(eq_txt, callback_data=f"adm_ge_eq:{int(r['id'])}")],
        [btn("← К подарку", callback_data=f"adm_gift_view:{int(r['id'])}")],
    ])
    return text, markup


def set_supporter_badge_db(user_id, badge_type, caption=""):
    with get_conn() as conn:
        if not badge_type or badge_type in ("none", "clear", "remove"):
            conn.execute("DELETE FROM user_status_badges WHERE user_id = ?", (int(user_id),))
            conn.commit()
            return "removed"
        conn.execute("""
            INSERT INTO user_status_badges (user_id, badge_type, caption, updated_at)
            VALUES (?, ?, ?, datetime('now'))
            ON CONFLICT(user_id) DO UPDATE SET
                badge_type = excluded.badge_type,
                caption = excluded.caption,
                updated_at = datetime('now')
        """, (int(user_id), str(badge_type), str(caption) if caption else None))
        conn.commit()
        return "set"


def generate_code(length=8):
    alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
    return "".join(RNG.choice(alphabet) for _ in range(length))


def create_giveaway(title, description, winners_count, channels, created_by):
    with get_conn() as conn:
        for _ in range(10):
            code = generate_code(8)
            exists = conn.execute("SELECT 1 FROM bot_giveaways WHERE code = ?", (code,)).fetchone()
            if not exists:
                break
        cur = conn.execute(
            """
            INSERT INTO bot_giveaways (code, title, description, winners_count, required_channels, status, created_by)
            VALUES (?, ?, ?, ?, ?, 'active', ?)
            """,
            (code, title.strip(), description.strip(), int(winners_count), json.dumps(channels), int(created_by)),
        )
        conn.commit()
        return cur.lastrowid, code


def get_giveaway_by_code(code):
    with get_conn() as conn:
        return conn.execute("SELECT * FROM bot_giveaways WHERE code = ?", (code.strip(),)).fetchone()


def get_giveaway_by_id(gid):
    with get_conn() as conn:
        return conn.execute("SELECT * FROM bot_giveaways WHERE id = ?", (int(gid),)).fetchone()


def list_giveaways(status=None, limit=15):
    with get_conn() as conn:
        if status:
            return conn.execute(
                "SELECT * FROM bot_giveaways WHERE status = ? ORDER BY id DESC LIMIT ?",
                (status, limit),
            ).fetchall()
        return conn.execute("SELECT * FROM bot_giveaways ORDER BY id DESC LIMIT ?", (limit,)).fetchall()


def count_entries(gid):
    with get_conn() as conn:
        row = conn.execute("SELECT COUNT(*) FROM bot_giveaway_entries WHERE giveaway_id = ?", (int(gid),)).fetchone()
        return int(row[0]) if row else 0


def has_entered(gid, user_id):
    with get_conn() as conn:
        return conn.execute(
            "SELECT 1 FROM bot_giveaway_entries WHERE giveaway_id = ? AND user_id = ?",
            (int(gid), int(user_id)),
        ).fetchone() is not None


def add_entry(gid, user):
    uid = int(user["id"])
    uname = str(user.get("username") or "").strip()
    fname = str(user.get("first_name") or "").strip()
    with get_conn() as conn:
        try:
            conn.execute(
                "INSERT INTO bot_giveaway_entries (giveaway_id, user_id, username, first_name) VALUES (?, ?, ?, ?)",
                (int(gid), uid, uname, fname),
            )
            conn.commit()
            return True
        except sqlite3.IntegrityError:
            return False


def get_winners(gid):
    with get_conn() as conn:
        return conn.execute(
            "SELECT * FROM bot_giveaway_winners WHERE giveaway_id = ? ORDER BY rank ASC",
            (int(gid),),
        ).fetchall()


def finish_giveaway_and_pick(gid):
    with get_conn() as conn:
        gw = conn.execute("SELECT * FROM bot_giveaways WHERE id = ?", (int(gid),)).fetchone()
        if not gw:
            return None, [], "Розыгрыш не найден."
        if gw["status"] != "active":
            winners = conn.execute(
                "SELECT * FROM bot_giveaway_winners WHERE giveaway_id = ? ORDER BY rank ASC",
                (int(gid),),
            ).fetchall()
            return gw, winners, "Розыгрыш уже завершён."
        entries = conn.execute(
            "SELECT user_id, username, first_name FROM bot_giveaway_entries WHERE giveaway_id = ?",
            (int(gid),),
        ).fetchall()
        if not entries:
            return gw, [], "Нет ни одного участника."
        pool = list(entries)
        RNG.shuffle(pool)
        count = max(1, min(int(gw["winners_count"]), len(pool)))
        picked = pool[:count]
        conn.execute("DELETE FROM bot_giveaway_winners WHERE giveaway_id = ?", (int(gid),))
        for idx, row in enumerate(picked, start=1):
            conn.execute(
                """
                INSERT INTO bot_giveaway_winners (giveaway_id, user_id, username, first_name, rank)
                VALUES (?, ?, ?, ?, ?)
                """,
                (int(gid), int(row["user_id"]), row["username"], row["first_name"], idx),
            )
        conn.execute(
            "UPDATE bot_giveaways SET status = 'ended', ended_at = datetime('now') WHERE id = ?",
            (int(gid),),
        )
        conn.commit()
        gw = conn.execute("SELECT * FROM bot_giveaways WHERE id = ?", (int(gid),)).fetchone()
        winners = conn.execute(
            "SELECT * FROM bot_giveaway_winners WHERE giveaway_id = ? ORDER BY rank ASC",
            (int(gid),),
        ).fetchall()
        return gw, winners, None


def delete_giveaway(gid):
    with get_conn() as conn:
        conn.execute("DELETE FROM bot_giveaway_winners WHERE giveaway_id = ?", (int(gid),))
        conn.execute("DELETE FROM bot_giveaway_entries WHERE giveaway_id = ?", (int(gid),))
        conn.execute("DELETE FROM bot_giveaways WHERE id = ?", (int(gid),))
        conn.commit()


def get_stats():
    with get_conn() as conn:
        active = conn.execute("SELECT COUNT(*) FROM bot_giveaways WHERE status = 'active'").fetchone()[0]
        ended = conn.execute("SELECT COUNT(*) FROM bot_giveaways WHERE status = 'ended'").fetchone()[0]
        entries = conn.execute("SELECT COUNT(*) FROM bot_giveaway_entries").fetchone()[0]
        uniq_users = conn.execute("SELECT COUNT(DISTINCT user_id) FROM bot_giveaway_entries").fetchone()[0]
        badges = 0
        try:
            badges = conn.execute("SELECT COUNT(*) FROM user_status_badges").fetchone()[0]
        except sqlite3.OperationalError:
            pass
    return active, ended, entries, uniq_users, badges


# ---------------------------------------------------------------------------
# Channel subscription checks & formatting
# ---------------------------------------------------------------------------

def parse_channels_input(text):
    text = (text or "").strip()
    if text in ("", "-", "0", "нет", "none", "skip"):
        return []
    out = []
    for raw in re.split(r"[\s,;]+", text):
        raw = raw.strip()
        if not raw:
            continue
        if raw.startswith("https://t.me/") or raw.startswith("http://t.me/") or raw.startswith("t.me/"):
            slug = raw.split("t.me/", 1)[1].split("?", 1)[0].strip("/")
            if slug and not slug.startswith("+") and not slug.startswith("joinchat"):
                raw = "@" + slug
        if re.fullmatch(r"@[A-Za-z0-9_]{4,64}", raw) or re.fullmatch(r"-?\d{6,20}", raw):
            if raw not in out:
                out.append(raw)
    return out


def format_channel_label(ch):
    if ch.startswith("@"):
        return f'<a href="https://t.me/{html.escape(ch[1:])}">{html.escape(ch)}</a>'
    return f"<code>{html.escape(ch)}</code>"


def check_user_subscriptions(user_id, channels):
    """Returns (ok, missing_channels, errors)."""
    missing = []
    errors = []
    for ch in channels:
        res = tg_api("getChatMember", {"chat_id": ch, "user_id": int(user_id)}, timeout=15)
        if not res.get("ok"):
            desc = str(res.get("description") or "error")
            errors.append(f"{ch}: {desc}")
            continue
        member = res.get("result") or {}
        status = str(member.get("status") or "")
        if status in ("creator", "administrator", "member"):
            continue
        if status == "restricted" and member.get("is_member"):
            continue
        missing.append(ch)
    if errors:
        return False, missing, errors
    return len(missing) == 0, missing, []


def format_user_mention(user_id, username, first_name):
    label = (first_name or "").strip() or (f"@{username}" if username else f"ID {user_id}")
    safe_label = html.escape(label)
    if username:
        return f'<a href="https://t.me/{html.escape(username)}">{safe_label}</a> (@{html.escape(username)})'
    return f'<a href="tg://user?id={int(user_id)}">{safe_label}</a> (<code>{int(user_id)}</code>)'


def format_uptime():
    sec = int(time.time() - START_TIME)
    h, rem = divmod(sec, 3600)
    m, s = divmod(rem, 60)
    if h:
        return f"{h}ч {m}м {s}с"
    if m:
        return f"{m}м {s}с"
    return f"{s}с"


def deep_link_for(code):
    if BOT_USERNAME:
        return f"https://t.me/{BOT_USERNAME}?start=gw_{code}"
    return f"gw_{code}"


# ---------------------------------------------------------------------------
# Nothing-style card renderers
# ---------------------------------------------------------------------------

def render_user_giveaway(gw, user_id):
    code = gw["code"]
    gid = gw["id"]
    channels = json.loads(gw["required_channels"] or "[]")
    total = count_entries(gid)
    is_ended = gw["status"] != "active"
    joined = has_entered(gid, user_id)

    lines = [
        f"● <b>NOTHINGGRAM // РОЗЫГРЫШ</b>",
        "",
        f"<b>{html.escape(gw['title'])}</b>",
    ]
    if gw["description"]:
        lines.append(html.escape(gw["description"]))
    lines.append("")
    lines.append(f"• Победителей: <code>{int(gw['winners_count'])}</code>")
    lines.append(f"• Участников: <code>{total}</code>")
    lines.append(f"• Статус: <code>{'ЗАВЕРШЁН' if is_ended else 'АКТИВЕН'}</code>")

    if channels:
        lines.append("")
        lines.append("• Условия подписки:")
        for ch in channels:
            lines.append(f"  — {format_channel_label(ch)}")

    rows = []
    if is_ended:
        winners = get_winners(gid)
        lines.append("")
        if winners:
            lines.append("<b>Победители:</b>")
            for w in winners:
                lines.append(f"  <code>{int(w['rank'])}.</code> {format_user_mention(w['user_id'], w['username'], w['first_name'])}")
        else:
            lines.append("<i>Победители не выбраны.</i>")
    else:
        for ch in channels:
            if ch.startswith("@"):
                rows.append([btn(f"Подписаться: {ch}", url=f"https://t.me/{ch[1:]}")])
        if joined:
            lines.append("")
            lines.append("✓ <b>Ты уже участвуешь.</b>")
            rows.append([btn("● ВЫ УЧАСТВУЕТЕ ✓", callback_data=f"gw_noop:{code}")])
            rows.append([btn("Обновить счётчик", callback_data=f"gw_refresh:{code}")])
        else:
            rows.append([btn("● ПРИНЯТЬ УЧАСТИЕ", callback_data=f"gw_join:{code}")])
            rows.append([btn("Обновить счётчик", callback_data=f"gw_refresh:{code}")])

    if is_admin(user_id):
        rows.append([btn("⚙ Управление (админ)", callback_data=f"adm_gw:{gid}")])

    return "\n".join(lines), kb(rows) if rows else None


def render_admin_home():
    active, ended, entries, uniq_users, badges = get_stats()
    has_bak = os.path.exists(BAK_PATH)
    text = (
        "● <b>NOTHINGGRAM // ПАНЕЛЬ АДМИНА</b>\n\n"
        f"• Активных розыгрышей: <code>{active}</code>\n"
        f"• Завершённых: <code>{ended}</code>\n"
        f"• Заявок / уник. юзеров: <code>{entries} / {uniq_users}</code>\n"
        f"• Бейджей в общей БД: <code>{badges}</code>\n"
        f"• Версия бота: <code>v{BOT_VERSION}</code> · uptime <code>{format_uptime()}</code>\n"
        f"• Откат (.bak): <code>{'ЕСТЬ' if has_bak else 'НЕТ'}</code>"
    )
    rows = [
        [btn("● СОЗДАТЬ РОЗЫГРЫШ", callback_data="adm_new")],
        [
            btn(f"Активные ({active})", callback_data="adm_list:active"),
            btn(f"Завершённые ({ended})", callback_data="adm_list:ended"),
        ],
        [
            btn("● Подарки NothingGram", callback_data="adm_gifts"),
            btn("Бейджи саппортерам", callback_data="adm_badges"),
        ],
        [
            btn("Обновить бота", callback_data="adm_update_info"),
            btn("Перезапуск", callback_data="adm_restart_ask"),
        ],
    ]
    if has_bak:
        rows.append([btn("Откатить на .bak", callback_data="adm_rollback_ask")])
    return text, kb(rows)


def render_admin_giveaway(gid):
    gw = get_giveaway_by_id(gid)
    if not gw:
        return "● Розыгрыш не найден.", kb([[btn("← Назад", callback_data="adm_home")]])
    code = gw["code"]
    channels = json.loads(gw["required_channels"] or "[]")
    total = count_entries(gid)
    link = deep_link_for(code)
    is_active = gw["status"] == "active"

    lines = [
        f"● <b>РОЗЫГРЫШ #{int(gw['id'])}</b>  <code>{html.escape(code)}</code>",
        "",
        f"<b>{html.escape(gw['title'])}</b>",
    ]
    if gw["description"]:
        lines.append(html.escape(gw["description"]))
    lines.extend([
        "",
        f"• Статус: <code>{'АКТИВЕН' if is_active else 'ЗАВЕРШЁН'}</code>",
        f"• Победителей: <code>{int(gw['winners_count'])}</code>",
        f"• Участников: <code>{total}</code>",
        f"• Условия: <code>{html.escape(', '.join(channels) if channels else 'без условий')}</code>",
        f"• Ссылка: <code>{html.escape(link)}</code>",
    ])
    if not is_active:
        winners = get_winners(gid)
        lines.append("")
        lines.append("<b>Победители:</b>")
        if winners:
            for w in winners:
                lines.append(f"  <code>{int(w['rank'])}.</code> {format_user_mention(w['user_id'], w['username'], w['first_name'])}")
        else:
            lines.append("  <i>нет</i>")

    rows = [
        [
            btn("Обновить", callback_data=f"adm_gw:{gid}"),
            btn("Пост для канала", callback_data=f"adm_post:{gid}"),
        ],
    ]
    if is_active:
        rows.append([btn("● РАЗЫГРАТЬ СЕЙЧАС", callback_data=f"adm_draw_ask:{gid}")])
    rows.append([
        btn("Удалить", callback_data=f"adm_del_ask:{gid}"),
        btn("← К списку", callback_data=f"adm_list:{gw['status']}"),
    ])
    return "\n".join(lines), kb(rows)


def render_channel_post(gw):
    code = gw["code"]
    channels = json.loads(gw["required_channels"] or "[]")
    link = deep_link_for(code)
    lines = [
        f"● <b>{html.escape(gw['title'])}</b>",
    ]
    if gw["description"]:
        lines.append("")
        lines.append(html.escape(gw["description"]))
    lines.append("")
    lines.append(f"• Победителей: <code>{int(gw['winners_count'])}</code>")
    if channels:
        lines.append("• Условие: подписка на " + ", ".join(format_channel_label(c) for c in channels))
    markup = kb([[btn("● УЧАСТВОВАТЬ", url=link)]]) if link.startswith("http") else None
    return "\n".join(lines), markup


# ---------------------------------------------------------------------------
# Self-update (Variant 1: document sent by ADMIN_ID in private chat)
# ---------------------------------------------------------------------------

def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def _find_pids_by_script(script_name):
    pids = []
    my_pid = os.getpid()
    if not os.path.isdir("/proc"):
        return pids
    for entry in os.listdir("/proc"):
        if not entry.isdigit():
            continue
        pid = int(entry)
        if pid == my_pid:
            continue
        try:
            with open(f"/proc/{pid}/cmdline", "rb") as f:
                raw = f.read()
            parts = [p.decode("utf-8", errors="ignore") for p in raw.split(b"\x00") if p]
            if any(os.path.basename(p) == script_name for p in parts[1:]):
                pids.append(pid)
        except OSError:
            continue
    return pids


def _restart_api_process():
    pids = _find_pids_by_script("nothinggram_badge_server.py")
    killed = []
    for pid in pids:
        try:
            os.kill(pid, signal.SIGTERM)
            killed.append(pid)
        except OSError:
            pass
    return killed


def _check_api_health(timeout_sec=12):
    url = f"http://127.0.0.1:{API_PORT}/api/gifts/equipped"
    deadline = time.time() + timeout_sec
    time.sleep(2.5)
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(url, timeout=2.5) as resp:
                if resp.status == 200:
                    payload = json.loads(resp.read().decode("utf-8"))
                    if payload.get("ok"):
                        return True, payload
        except Exception:
            pass
        time.sleep(1.0)
    return False, None


# ---------------------------------------------------------------------------
# NGF (Nothing Gift Script v1) parser & atomic batch executor
# ---------------------------------------------------------------------------

ALLOWED_BADGES = ("plugin", "artist", "app", "none", "clear", "remove")
NGF_EXAMPLE_TEXT = """# Nothing Gift Script v1
NGF 1
NOTIFY on
MODE dryrun
ONCE_KEY example_batch_001

# Пресет для повторного использования
PRESET old_gold glow=gold bg=transparent pattern=echo from="NothingGram Olds"

# Массовая выдача (можно random для glow/bg/pattern)
GRANT larp_award TO 111111111,222222222 USE old_gold
GRANT yes_meme TO 333333333 glow=random bg=random pattern=random equip=yes

# Настроить существующий подарок по ID (тип и номер # менять нельзя!)
# EDIT 42 glow=silver bg=snow pattern=none from="От Кактуса" equip=yes

# Удалить подарок по ID или все подарки типа у юзера
# DELETE 17
# DELETE_ALL death_girl FROM 444444444

# Массовые бейджи саппортеров (plugin / artist / app / none)
# BADGE plugin TO 111111111,222222222 caption="Dev"
# BADGE none TO 333333333
"""


def _ngf_roll(kind):
    if kind == "glow":
        return RNG.choices(["nothing_red", "silver", "gold", "black"], weights=[45, 25, 12, 18], k=1)[0]
    if kind == "bg":
        return RNG.choices(
            ["obsidian", "crimson", "midnight", "slate", "emerald", "amber", "plum", "snow", "transparent"],
            weights=[20, 14, 14, 12, 10, 10, 9, 8, 3], k=1
        )[0]
    return RNG.choices(
        ["stars", "dots", "diamonds", "lightning", "hearts", "snow", "none", "echo"],
        weights=[22, 20, 15, 14, 12, 12, 4, 1], k=1
    )[0]


def _ngf_parse_bool(val):
    v = str(val).strip().lower()
    if v in ("1", "true", "yes", "on", "да"):
        return True
    if v in ("0", "false", "no", "off", "нет"):
        return False
    return None


def _ngf_parse_uids(raw):
    out = []
    for part in str(raw).split(","):
        p = part.strip()
        if not p:
            continue
        if not p.isdigit() or int(p) <= 0:
            raise ValueError(f"некорректный user_id: {p}")
        uid = int(p)
        if uid not in out:
            out.append(uid)
    if not out:
        raise ValueError("пустой список user_id")
    return out


def _ngf_parse_kv(tokens, preset_map=None, allow_random=True, allow_from=True, allow_equip=True, allow_caption=False):
    attrs = {}
    i = 0
    while i < len(tokens):
        tok = tokens[i]
        if tok.upper() == "USE":
            if i + 1 >= len(tokens):
                raise ValueError("после USE нужно имя пресета")
            pname = tokens[i + 1]
            if not preset_map or pname not in preset_map:
                raise ValueError(f"неизвестный пресет: {pname}")
            for k, v in preset_map[pname].items():
                attrs[k] = v
            i += 2
            continue
        if "=" not in tok:
            raise ValueError(f"ожидался параметр key=value, получено: {tok}")
        k, v = tok.split("=", 1)
        k = k.strip().lower()
        v = v.strip()
        if k in ("gift_type", "type", "issue", "issue_number", "number"):
            raise ValueError(f"параметр {k} менять запрещено (тип и номер фиксированы)")
        elif k == "glow":
            vl = v.lower()
            if vl in ("random", "rnd") and allow_random:
                attrs["glow"] = "random"
            elif vl in ALLOWED_GLOW:
                attrs["glow"] = vl
            else:
                raise ValueError(f"неизвестный glow: {v}")
        elif k == "bg":
            vl = v.lower()
            if vl in ("random", "rnd") and allow_random:
                attrs["bg"] = "random"
            elif vl in ALLOWED_BG:
                attrs["bg"] = vl
            else:
                raise ValueError(f"неизвестный bg: {v}")
        elif k in ("pattern", "pat"):
            vl = v.lower()
            if vl in ("random", "rnd") and allow_random:
                attrs["pattern"] = "random"
            elif vl in ALLOWED_PAT:
                attrs["pattern"] = vl
            else:
                raise ValueError(f"неизвестный pattern: {v}")
        elif k in ("from", "from_name") and allow_from:
            attrs["from_name"] = v[:64]
        elif k in ("equip", "equipped") and allow_equip:
            b = _ngf_parse_bool(v)
            if b is None:
                raise ValueError(f"некорректный equip: {v} (yes/no)")
            attrs["equipped"] = b
        elif k == "caption" and allow_caption:
            attrs["caption"] = v[:80]
        else:
            raise ValueError(f"неизвестный параметр: {k}")
        i += 1
    return attrs


def parse_ngf_script(src):
    """Parses and validates a .ngf script against the current SQLite catalog & gifts."""
    errors = []
    ops = []
    presets = {}
    notify = True
    mode = "apply"
    once_key = ""
    counts = {"GRANT": 0, "EDIT": 0, "DELETE": 0, "DELETE_ALL": 0, "BADGE": 0}

    with get_conn() as conn:
        catalog = {r["gift_type"]: (r["title"], r["description"] or "") for r in conn.execute("SELECT gift_type, title, description FROM gift_catalog").fetchall()}
        existing_gift_ids = {int(r["id"]) for r in conn.execute("SELECT id FROM user_gifts").fetchall()}
        already_applied_keys = {r["once_key"] for r in conn.execute("SELECT once_key FROM ngf_applied_batches").fetchall()}

    for lineno, raw_line in enumerate(src.splitlines(), start=1):
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        try:
            tokens = shlex.split(line, comments=True, posix=True)
        except ValueError as e:
            errors.append(f"Стр. {lineno}: ошибка кавычек ({e})")
            continue
        if not tokens:
            continue
        cmd = tokens[0].upper()
        try:
            if cmd == "NGF":
                if len(tokens) < 2 or tokens[1] != "1":
                    raise ValueError("поддерживается только заголовок `NGF 1`")
            elif cmd == "NOTIFY":
                if len(tokens) != 2:
                    raise ValueError("формат: NOTIFY on|off")
                b = _ngf_parse_bool(tokens[1])
                if b is None:
                    raise ValueError("ожидалось on/off")
                notify = b
            elif cmd == "MODE":
                if len(tokens) != 2 or tokens[1].lower() not in ("apply", "dryrun"):
                    raise ValueError("формат: MODE apply|dryrun")
                mode = tokens[1].lower()
            elif cmd == "ONCE_KEY":
                if len(tokens) != 2 or not re.fullmatch(r"[A-Za-z0-9_.-]{1,64}", tokens[1]):
                    raise ValueError("ключ ONCE_KEY: 1–64 лат. букв/цифр/._-")
                once_key = tokens[1]
            elif cmd == "PRESET":
                if len(tokens) < 3:
                    raise ValueError("формат: PRESET <name> glow=... bg=... pattern=...")
                pname = tokens[1]
                if not re.fullmatch(r"[A-Za-z0-9_-]{1,32}", pname):
                    raise ValueError(f"некорректное имя пресета: {pname}")
                presets[pname] = _ngf_parse_kv(tokens[2:], preset_map=presets)
            elif cmd == "GRANT":
                if len(tokens) < 4 or tokens[2].upper() != "TO":
                    raise ValueError("формат: GRANT <gift_type> TO <uid1,uid2> [USE <preset>] [glow=...] ...")
                gtype = tokens[1]
                if gtype not in catalog:
                    raise ValueError(f"неизвестный тип подарка: {gtype} (есть: {', '.join(sorted(catalog))})")
                uids = _ngf_parse_uids(tokens[3])
                attrs = _ngf_parse_kv(tokens[4:], preset_map=presets)
                for uid in uids:
                    ops.append({
                        "op": "GRANT", "line": lineno, "user_id": uid, "gift_type": gtype,
                        "glow": attrs.get("glow", "nothing_red"),
                        "bg": attrs.get("bg", "obsidian"),
                        "pattern": attrs.get("pattern", "stars"),
                        "from_name": attrs.get("from_name", "NothingGram"),
                        "equipped": bool(attrs.get("equipped", True)),
                    })
                    counts["GRANT"] += 1
            elif cmd == "EDIT":
                if len(tokens) < 3 or not tokens[1].isdigit():
                    raise ValueError("формат: EDIT <gift_id> [glow=...] [bg=...] [pattern=...] [from=...] [equip=...]")
                gid = int(tokens[1])
                if gid not in existing_gift_ids:
                    raise ValueError(f"подарок ID {gid} не найден в базе")
                attrs = _ngf_parse_kv(tokens[2:], preset_map=presets, allow_random=False)
                if not attrs:
                    raise ValueError("нет ни одного параметра для EDIT")
                ops.append({"op": "EDIT", "line": lineno, "gift_id": gid, "attrs": attrs})
                counts["EDIT"] += 1
            elif cmd == "DELETE":
                if len(tokens) != 2 or not tokens[1].isdigit():
                    raise ValueError("формат: DELETE <gift_id>")
                gid = int(tokens[1])
                if gid not in existing_gift_ids:
                    raise ValueError(f"подарок ID {gid} не найден в базе")
                ops.append({"op": "DELETE", "line": lineno, "gift_id": gid})
                counts["DELETE"] += 1
            elif cmd == "DELETE_ALL":
                if len(tokens) != 4 or tokens[2].upper() != "FROM":
                    raise ValueError("формат: DELETE_ALL <gift_type> FROM <uid1,uid2>")
                gtype = tokens[1]
                if gtype not in catalog:
                    raise ValueError(f"неизвестный тип подарка: {gtype}")
                for uid in _ngf_parse_uids(tokens[3]):
                    ops.append({"op": "DELETE_ALL", "line": lineno, "user_id": uid, "gift_type": gtype})
                    counts["DELETE_ALL"] += 1
            elif cmd == "BADGE":
                if len(tokens) < 4 or tokens[2].upper() != "TO":
                    raise ValueError("формат: BADGE <plugin|artist|app|none> TO <uid1,uid2> [caption=\"...\"]")
                btype = tokens[1].lower()
                if btype not in ALLOWED_BADGES:
                    raise ValueError(f"неизвестный бейдж: {btype}")
                uids = _ngf_parse_uids(tokens[3])
                attrs = _ngf_parse_kv(tokens[4:], preset_map=None, allow_random=False, allow_from=False, allow_equip=False, allow_caption=True)
                for uid in uids:
                    ops.append({"op": "BADGE", "line": lineno, "user_id": uid, "badge_type": btype, "caption": attrs.get("caption", "")})
                    counts["BADGE"] += 1
            else:
                raise ValueError(f"неизвестная команда: {cmd}")
        except ValueError as e:
            errors.append(f"Стр. {lineno}: {e}")

        if len(ops) > MAX_NGF_OPS:
            errors.append(f"Превышен лимит команд ({MAX_NGF_OPS} максимум).")
            break

    if once_key and once_key in already_applied_keys:
        errors.insert(0, f"Ключ ONCE_KEY <code>{html.escape(once_key)}</code> уже применялся ранее (защита от повторной выдачи).")
    if not errors and not ops:
        errors.append("В файле нет ни одной выполняемой команды.")

    return {
        "ok": len(errors) == 0,
        "errors": errors,
        "ops": ops,
        "counts": counts,
        "notify": notify,
        "mode": mode,
        "once_key": once_key,
    }


def execute_ngf_batch(batch, filename=""):
    """Executes all parsed NGF operations atomically in a single SQLite transaction."""
    now_sec = int(time.time())
    issued_log = []
    notifications = []
    done = {"GRANT": 0, "EDIT": 0, "DELETE": 0, "DELETE_ALL": 0, "BADGE": 0}
    deleted_total = 0

    conn = get_conn()
    try:
        conn.execute("BEGIN IMMEDIATE")
        if batch.get("once_key"):
            exists = conn.execute("SELECT 1 FROM ngf_applied_batches WHERE once_key = ?", (batch["once_key"],)).fetchone()
            if exists:
                conn.rollback()
                return False, f"ONCE_KEY '{batch['once_key']}' уже применён.", None
        for item in batch["ops"]:
            op = item["op"]
            if op == "GRANT":
                uid = int(item["user_id"])
                gtype = item["gift_type"]
                glow = _ngf_roll("glow") if item["glow"] == "random" else item["glow"]
                bg = _ngf_roll("bg") if item["bg"] == "random" else item["bg"]
                pat = _ngf_roll("pattern") if item["pattern"] == "random" else item["pattern"]
                cat = conn.execute("SELECT title, description, next_issue FROM gift_catalog WHERE gift_type = ?", (gtype,)).fetchone()
                title, desc, issue_num = (cat["title"], cat["description"] or "", int(cat["next_issue"])) if cat else (gtype, "", 0)
                if cat:
                    conn.execute("UPDATE gift_catalog SET next_issue = ? WHERE gift_type = ?", (issue_num + 1, gtype))
                if item["equipped"] and uid != 6322581754:
                    eq_rows = conn.execute(
                        "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 ORDER BY id ASC",
                        (uid,),
                    ).fetchall()
                    while len(eq_rows) >= 2:
                        oldest_id = int(eq_rows.pop(0)["id"])
                        conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
                cur = conn.execute("""
                    INSERT INTO user_gifts (user_id, gift_type, title, description, issue_number, glow, bg, pattern, from_name, date_sec, equipped)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, (uid, gtype, title, desc, issue_num, glow, bg, pat, item["from_name"], now_sec, 1 if item["equipped"] else 0))
                done["GRANT"] += 1
                serial = f"#{issue_num:06d}"
                issued_log.append(f"• GRANT {title} {serial} → {uid} ({glow}/{bg}/{pat})")
                notifications.append((uid, (
                    f"● <b>ТЕБЕ ПРИШЁЛ ПОДАРОК NOTHINGGRAM</b>\n\n"
                    f"<b>{html.escape(title)}</b>  <code>{serial}</code>\n"
                    f"• Свечение: <code>{html.escape(glow)}</code>\n"
                    f"• Фон: <code>{html.escape(bg)}</code>\n"
                    f"• Узор: <code>{html.escape(pat)}</code>\n"
                    f"• От: <code>{html.escape(item['from_name'])}</code>\n\n"
                    "Открой NothingGram — он уже ждёт в профиле!"
                )))
            elif op == "EDIT":
                gid = int(item["gift_id"])
                existing = conn.execute("SELECT user_id, title, issue_number FROM user_gifts WHERE id = ?", (gid,)).fetchone()
                if not existing:
                    raise RuntimeError(f"Стр. {item['line']}: подарок ID {gid} исчез")
                attrs = item["attrs"]
                sets, params = [], []
                for col in ("glow", "bg", "pattern", "from_name"):
                    if col in attrs:
                        sets.append(f"{col} = ?"); params.append(attrs[col])
                if "equipped" in attrs:
                    eq_int = 1 if attrs["equipped"] else 0
                    owner_uid = int(existing["user_id"])
                    if eq_int == 1 and owner_uid != 6322581754:
                        eq_rows = conn.execute(
                            "SELECT id FROM user_gifts WHERE user_id = ? AND equipped = 1 AND id != ? ORDER BY id ASC",
                            (owner_uid, gid),
                        ).fetchall()
                        while len(eq_rows) >= 2:
                            oldest_id = int(eq_rows.pop(0)["id"])
                            conn.execute("UPDATE user_gifts SET equipped = 0 WHERE id = ?", (oldest_id,))
                    sets.append("equipped = ?"); params.append(eq_int)
                if sets:
                    params.append(gid)
                    conn.execute(f"UPDATE user_gifts SET {', '.join(sets)} WHERE id = ?", params)
                done["EDIT"] += 1
                issued_log.append(f"• EDIT ID {gid} (#{int(existing['issue_number']):06d} {existing['title']})")
            elif op == "DELETE":
                gid = int(item["gift_id"])
                cur = conn.execute("DELETE FROM user_gifts WHERE id = ?", (gid,))
                deleted_total += max(0, cur.rowcount)
                done["DELETE"] += 1
                issued_log.append(f"• DELETE ID {gid}")
            elif op == "DELETE_ALL":
                cur = conn.execute("DELETE FROM user_gifts WHERE user_id = ? AND gift_type = ?", (int(item["user_id"]), item["gift_type"]))
                deleted_total += max(0, cur.rowcount)
                done["DELETE_ALL"] += 1
                issued_log.append(f"• DELETE_ALL {item['gift_type']} FROM {item['user_id']} (-{max(0, cur.rowcount)})")
            elif op == "BADGE":
                uid = int(item["user_id"])
                btype = item["badge_type"]
                if btype in ("none", "clear", "remove"):
                    conn.execute("DELETE FROM user_status_badges WHERE user_id = ?", (uid,))
                    issued_log.append(f"• BADGE remove → {uid}")
                else:
                    cap = item.get("caption") or None
                    conn.execute("""
                        INSERT INTO user_status_badges (user_id, badge_type, caption, updated_at)
                        VALUES (?, ?, ?, datetime('now'))
                        ON CONFLICT(user_id) DO UPDATE SET
                            badge_type = excluded.badge_type,
                            caption = excluded.caption,
                            updated_at = datetime('now')
                    """, (uid, btype, cap))
                    issued_log.append(f"• BADGE {btype} → {uid}")
                    notifications.append((uid, (
                        f"● <b>ТЕБЕ ВЫДАН БЕЙДЖ САППОРТЕРА</b>\n\n"
                        f"Бейдж: <code>{html.escape(btype)}</code>"
                        + (f"\nПодпись: <code>{html.escape(cap)}</code>" if cap else "")
                    )))
                done["BADGE"] += 1

        if batch.get("once_key"):
            conn.execute(
                "INSERT INTO ngf_applied_batches (once_key, filename, ops_count) VALUES (?, ?, ?)",
                (batch["once_key"], filename[:120], len(batch["ops"])),
            )
        conn.commit()
    except Exception as e:
        conn.rollback()
        return False, str(e), None
    finally:
        conn.close()

    notified = 0
    if batch.get("notify"):
        for uid, msg_html in notifications:
            res = send_message(uid, msg_html)
            if res.get("ok"):
                notified += 1
            time.sleep(0.06)

    return True, None, {
        "done": done,
        "deleted_total": deleted_total,
        "issued_log": issued_log,
        "notified": notified,
        "notify_total": len(notifications) if batch.get("notify") else 0,
    }


def get_tester_ids():
    with get_conn() as conn:
        rows = conn.execute("SELECT user_id, note FROM testers ORDER BY added_at ASC").fetchall()
    return [(int(r["user_id"]), str(r["note"] or "")) for r in rows]


def is_tester(user_id):
    if is_admin(user_id):
        return True
    try:
        uid = int(user_id)
    except Exception:
        return False
    with get_conn() as conn:
        row = conn.execute("SELECT 1 FROM testers WHERE user_id = ?", (uid,)).fetchone()
    return row is not None


def send_document_bytes(chat_id, filename, content_bytes, caption=""):
    boundary = "----NGDocBoundary" + secrets.token_hex(8)
    parts = [
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n{int(chat_id)}\r\n".encode("utf-8"),
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"caption\"\r\n\r\n{caption}\r\n".encode("utf-8"),
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"document\"; filename=\"{filename}\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n".encode("utf-8") + content_bytes + b"\r\n",
        f"--{boundary}--\r\n".encode("utf-8"),
    ]
    body = b"".join(parts)
    url = f"https://api.telegram.org/bot{BOT_TOKEN}/sendDocument"
    req = urllib.request.Request(url, data=body, headers={"Content-Type": f"multipart/form-data; boundary={boundary}"})
    try:
        with urllib.request.urlopen(req, timeout=25) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        return {"ok": False, "description": str(e)}


def build_bug_digest_text(since_hours=24):
    cutoff = int(time.time()) - int(since_hours) * 3600
    with get_conn() as conn:
        rows = conn.execute("""
            SELECT stack_hash, count, app_version, version_code, device_model, android_ver,
                   source, title, stack_trace, note, first_seen, last_seen
            FROM bug_reports WHERE last_seen >= ? ORDER BY count DESC, last_seen DESC LIMIT 100
        """, (cutoff,)).fetchall()
    msk_now = time.strftime("%Y-%m-%d %H:%M MSK", time.gmtime(time.time() + 3 * 3600))
    total_hits = sum(int(r["count"]) for r in rows)
    lines = [
        f"# NothingGram Bug & Crash Digest",
        f"Generated: {msk_now}",
        f"Window: last {since_hours}h | Unique: {len(rows)} | Total hits: {total_hits}",
        "",
    ]
    if not rows:
        lines.append("No bug reports recorded in this period.")
        return "\n".join(lines), 0, 0
    for idx, r in enumerate(rows, 1):
        last_str = time.strftime("%Y-%m-%d %H:%M MSK", time.gmtime(int(r["last_seen"]) + 3 * 3600))
        lines.append(f"## {idx}. [{str(r['source']).upper()}] x{r['count']} — {r['title']}")
        lines.append(f"- Hash: `{r['stack_hash'][:12]}` | Last: {last_str}")
        lines.append(f"- Version: {r['app_version']} ({r['version_code']}) | Device: {r['device_model']} | Android: {r['android_ver']}")
        if r["note"]:
            lines.append(f"- Note: {r['note']}")
        st = (r["stack_trace"] or "").strip()
        if st:
            excerpt = "\n".join(st.splitlines()[:25])
            lines.append("```text")
            lines.append(excerpt)
            lines.append("```")
        lines.append("")
    return "\n".join(lines), len(rows), total_hits


def send_bug_digest_to(chat_ids, since_hours=24, skip_if_empty=False):
    text, uniq, total = build_bug_digest_text(since_hours)
    if skip_if_empty and uniq == 0:
        return 0
    day = time.strftime("%Y%m%d", time.gmtime(time.time() + 3 * 3600))
    fname = f"nothinggram_bug_digest_{day}.md"
    caption = f"NothingGram Bug Digest ({since_hours}h): {uniq} unique / {total} hits"
    data = text.encode("utf-8")
    sent = 0
    for cid in dict.fromkeys(int(x) for x in chat_ids if x):
        res = send_document_bytes(cid, fname, data, caption=caption)
        if res.get("ok"):
            sent += 1
        time.sleep(0.1)
    return sent


def daily_bug_digest_loop():
    while True:
        try:
            now_msk = time.gmtime(time.time() + 3 * 3600)
            day_key = time.strftime("%Y-%m-%d", now_msk)
            if now_msk.tm_hour >= DIGEST_HOUR_MSK:
                with get_conn() as conn:
                    row = conn.execute("SELECT val FROM bot_kv WHERE key = 'last_bug_digest_day'").fetchone()
                    last_day = row["val"] if row else ""
                if last_day != day_key:
                    recipients = list(ADMIN_IDS) + [t[0] for t in get_tester_ids()]
                    sent = send_bug_digest_to(recipients, since_hours=24, skip_if_empty=True)
                    with get_conn() as conn:
                        conn.execute(
                            "INSERT INTO bot_kv (key, val) VALUES ('last_bug_digest_day', ?) "
                            "ON CONFLICT(key) DO UPDATE SET val = excluded.val",
                            (day_key,),
                        )
                        conn.commit()
                    print(f"[Digest] {day_key} sent to {sent} recipient(s)", flush=True)
        except Exception as e:
            print(f"[Digest] loop error: {e}", flush=True)
        time.sleep(60)


def send_ngf_example_document(chat_id):
    """Uploads a ready-to-edit example.ngf document using multipart/form-data (stdlib only)."""
    boundary = "----NGFBoundary" + secrets.token_hex(8)
    content = NGF_EXAMPLE_TEXT.encode("utf-8")
    parts = [
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n{int(chat_id)}\r\n".encode("utf-8"),
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"caption\"\r\n\r\nПример .ngf (по умолчанию MODE dryrun — безопасно). Отредактируй, поставь MODE apply и кинь обратно в бота.\r\n".encode("utf-8"),
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"document\"; filename=\"example.ngf\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n".encode("utf-8") + content + b"\r\n",
        f"--{boundary}--\r\n".encode("utf-8"),
    ]
    body = b"".join(parts)
    url = f"https://api.telegram.org/bot{BOT_TOKEN}/sendDocument"
    req = urllib.request.Request(url, data=body, headers={"Content-Type": f"multipart/form-data; boundary={boundary}"})
    try:
        with urllib.request.urlopen(req, timeout=25) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        return {"ok": False, "description": str(e)}


def handle_ngf_document(chat_id, user_id, doc, raw_name):
    file_size = int(doc.get("file_size") or 0)
    if file_size > MAX_NGF_BYTES:
        send_message(chat_id, f"● NGF-файл слишком большой (<code>{file_size}</code> байт, макс. <code>{MAX_NGF_BYTES}</code>).")
        return
    data, err = tg_download_file(doc["file_id"], max_bytes=MAX_NGF_BYTES)
    if err:
        send_message(chat_id, f"● Не удалось скачать NGF:\n<code>{html.escape(err)}</code>")
        return
    try:
        src = data.decode("utf-8")
    except UnicodeDecodeError:
        send_message(chat_id, "● NGF-файл должен быть в кодировке UTF-8.")
        return

    parsed = parse_ngf_script(src)
    if not parsed["ok"]:
        err_lines = "\n".join(f"• {e}" for e in parsed["errors"][:15])
        more = f"\n<i>…и ещё {len(parsed['errors']) - 15} ошибок.</i>" if len(parsed["errors"]) > 15 else ""
        send_message(
            chat_id,
            f"● <b>ОШИБКИ В NGF</b> (<code>{html.escape(raw_name)}</code>)\nБаза не тронута:\n\n{err_lines}{more}",
            reply_markup=kb([[btn("Справка NGF", callback_data="adm_ngf_help"), btn("Панель", callback_data="adm_home")]]),
        )
        return

    c = parsed["counts"]
    summary = (
        f"• GRANT: <code>{c['GRANT']}</code>  ·  EDIT: <code>{c['EDIT']}</code>\n"
        f"• DELETE: <code>{c['DELETE']}</code>  ·  DELETE_ALL: <code>{c['DELETE_ALL']}</code>\n"
        f"• BADGE: <code>{c['BADGE']}</code>\n"
        f"• Всего операций: <code>{len(parsed['ops'])}</code>\n"
        f"• Уведомления (NOTIFY): <code>{'ON' if parsed['notify'] else 'OFF'}</code>\n"
        f"• Ключ защиты (ONCE_KEY): <code>{html.escape(parsed['once_key'] or 'нет')}</code>\n"
        f"• Режим: <code>{parsed['mode'].upper()}</code>"
    )
    if parsed["mode"] == "dryrun":
        send_message(
            chat_id,
            f"● <b>NGF DRY-RUN OK</b> (<code>{html.escape(raw_name)}</code>)\n\n{summary}\n\n"
            "<i>Это проверка — база не изменена. Для запуска смени <code>MODE dryrun</code> на <code>MODE apply</code>.</i>",
            reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts")]]),
        )
        return

    PENDING_NGF[user_id] = {
        "filename": raw_name,
        "sha256": sha256_bytes(data),
        **parsed,
    }
    send_message(
        chat_id,
        f"● <b>NGF СКРИПТ ГОТОВ К ЗАПУСКУ</b>\nФайл: <code>{html.escape(raw_name)}</code>\n\n{summary}\n\n"
        "Все строки прошли проверку. Выполнить одной транзакцией?",
        reply_markup=kb([
            [btn(f"● ВЫПОЛНИТЬ ({len(parsed['ops'])})", callback_data="adm_ngf_run")],
            [btn("Отмена", callback_data="adm_ngf_cancel")],
        ]),
    )


def handle_admin_document(chat_id, user_id, doc):
    raw_name = str(doc.get("file_name") or "").strip()
    filename = os.path.basename(raw_name).lower()
    if filename.endswith(".ngf"):
        handle_ngf_document(chat_id, user_id, doc, raw_name or "script.ngf")
        return
    if filename not in ALLOWED_UPDATE_FILES:
        allowed_list = ", ".join(f"<code>{k}</code>" for k in ALLOWED_UPDATE_FILES)
        send_message(
            chat_id,
            f"● Неизвестный файл <code>{html.escape(raw_name or '?')}</code>.\n"
            f"Можно кидать: {allowed_list} или скрипт <code>*.ngf</code>",
        )
        return
    spec = ALLOWED_UPDATE_FILES[filename]
    file_size = int(doc.get("file_size") or 0)
    if file_size > MAX_UPDATE_BYTES:
        send_message(chat_id, f"● Файл слишком большой (<code>{file_size}</code> байт, максимум <code>{MAX_UPDATE_BYTES}</code>).")
        return
    data, err = tg_download_file(doc["file_id"], max_bytes=MAX_UPDATE_BYTES)
    if err:
        send_message(chat_id, f"● Не удалось скачать файл:\n<code>{html.escape(err)}</code>")
        return
    if len(data) < MIN_UPDATE_BYTES:
        send_message(chat_id, "● Файл подозрительно маленький, обновление отклонено.")
        return
    try:
        src = data.decode("utf-8")
    except UnicodeDecodeError:
        send_message(chat_id, "● Файл должен быть в кодировке UTF-8.")
        return

    missing = [m for m in spec["markers"] if m not in src]
    if missing:
        send_message(
            chat_id,
            f"● Файл <code>{filename}</code> не прошёл проверку маркеров: <code>{html.escape(', '.join(missing))}</code>.",
        )
        return

    target_path = os.path.join(BASE_DIR, filename)
    staging_path = target_path + ".new"
    try:
        with open(staging_path, "wb") as f:
            f.write(data)
        py_compile.compile(staging_path, doraise=True)
    except Exception as e:
        if os.path.exists(staging_path):
            os.remove(staging_path)
        send_message(chat_id, f"● Ошибка синтаксиса, обновление отменено:\n<code>{html.escape(str(e)[:600])}</code>")
        return

    ver_match = re.search(r'BOT_VERSION\s*=\s*["\']([^"\']+)["\']', src) if filename == "nothinggram_bot.py" else None
    new_ver = ver_match.group(1) if ver_match else ""
    digest = sha256_bytes(data)
    PENDING_UPDATES[user_id] = {
        "sha256": digest,
        "size": len(data),
        "filename": filename,
        "target_path": target_path,
        "staging_path": staging_path,
        "restart": spec["restart"],
        "version": new_ver,
    }
    if spec["restart"] == "bot":
        action_note = "Старая версия сохранится в <code>.bak</code>. Бот перезапустится; если упадёт в первые 15 сек — <code>runner.py</code> откатит."
        ver_line = f"• Версия: <code>v{html.escape(BOT_VERSION)}</code> → <code>v{html.escape(new_ver or 'unknown')}</code>\n"
    elif spec["restart"] == "api":
        action_note = "Старая версия сохранится в <code>.bak</code>. Я перезапущу API через <code>runner.py</code> и проверю health — при сбое сам откачу."
        ver_line = ""
    else:
        action_note = "Старая версия сохранится в <code>.bak</code>. <code>runner.py</code> подхватится при следующем перезапуске контейнера."
        ver_line = ""
    text = (
        "● <b>ОБНОВЛЕНИЕ ГОТОВО К ПРИМЕНЕНИЮ</b>\n\n"
        f"• Файл: <code>{html.escape(filename)}</code>\n"
        f"• Размер: <code>{len(data)}</code> байт\n"
        f"{ver_line}"
        f"• SHA-256: <code>{digest[:32]}…</code>\n"
        "• Синтаксис: <code>OK (py_compile)</code>\n\n"
        f"{action_note}"
    )
    markup = kb([
        [btn("● ПОДТВЕРДИТЬ И ПРИМЕНИТЬ", callback_data="adm_upd_confirm")],
        [btn("Отмена", callback_data="adm_upd_cancel")],
    ])
    send_message(chat_id, text, reply_markup=markup)


def apply_staged_update(admin_chat_id, user_id):
    meta = PENDING_UPDATES.pop(user_id, None)
    if not meta:
        return False, None, "Нет подготовленного файла обновления."
    staging_path = meta.get("staging_path") or STAGING_PATH
    target_path = meta.get("target_path") or SCRIPT_PATH
    bak_path = target_path + ".bak"
    if not os.path.exists(staging_path):
        return False, None, "Staging-файл не найден."
    try:
        with open(staging_path, "rb") as f:
            data = f.read()
        if sha256_bytes(data) != meta["sha256"]:
            os.remove(staging_path)
            return False, None, "SHA-256 staging-файла не совпал, отменено."
        py_compile.compile(staging_path, doraise=True)
        if os.path.exists(target_path):
            shutil.copy2(target_path, bak_path)
        os.replace(staging_path, target_path)
        if meta["restart"] == "bot":
            with open(UPDATE_NOTIFY_FILE, "w", encoding="utf-8") as f:
                json.dump({"chat_id": int(admin_chat_id), "version": meta.get("version") or "updated", "sha256": meta["sha256"][:16]}, f)
        return True, meta, None
    except Exception as e:
        return False, None, str(e)


def send_startup_notices():
    if os.path.exists(ROLLBACK_FLAG_FILE):
        try:
            with open(ROLLBACK_FLAG_FILE, "r", encoding="utf-8") as f:
                reason = f.read().strip()
            os.remove(ROLLBACK_FLAG_FILE)
            for aid in ADMIN_IDS:
                send_message(aid, f"● <b>АВТО-ОТКАТ ВЫПОЛНЕН</b>\nНовая версия упала: <code>{html.escape(reason)}</code>\nРаботает прежняя версия <code>v{BOT_VERSION}</code>.")
        except Exception as e:
            print(f"[Bot] rollback notice error: {e}", flush=True)

    if os.path.exists(UPDATE_NOTIFY_FILE):
        try:
            with open(UPDATE_NOTIFY_FILE, "r", encoding="utf-8") as f:
                info = json.load(f)
            os.remove(UPDATE_NOTIFY_FILE)
            cid = info.get("chat_id")
            sha = info.get("sha256", "")
            if cid:
                send_message(cid, f"● <b>БОТ ОБНОВЛЁН</b>\nАктивная версия: <code>v{BOT_VERSION}</code>\nSHA-256: <code>{html.escape(sha)}…</code>")
        except Exception as e:
            print(f"[Bot] update notice error: {e}", flush=True)


# ---------------------------------------------------------------------------
# Message & callback handlers
# ---------------------------------------------------------------------------

def handle_wizard_step(chat_id, user_id, text):
    st = ADMIN_STATES.get(user_id)
    if not st:
        return False
    step = st["step"]
    data = st["data"]

    if text.strip().lower() in ("/cancel", "отмена"):
        ADMIN_STATES.pop(user_id, None)
        send_message(chat_id, "● Создание отменено.", reply_markup=kb([[btn("Открыть панель", callback_data="adm_home")]]))
        return True

    if step == "title":
        if len(text.strip()) < 2:
            send_message(chat_id, "● Введи нормальное название (минимум 2 символа) или /cancel.")
            return True
        data["title"] = text.strip()[:120]
        st["step"] = "description"
        send_message(chat_id, "● Шаг 2/4 — <b>Описание / приз</b>\nОтправь текст (или <code>-</code>, если без описания).")
        return True

    if step == "description":
        val = text.strip()
        data["description"] = "" if val in ("-", "0") else val[:1500]
        st["step"] = "winners"
        send_message(chat_id, "● Шаг 3/4 — <b>Количество победителей</b>\nВведи число от <code>1</code> до <code>100</code>.")
        return True

    if step == "winners":
        if not text.strip().isdigit() or not (1 <= int(text.strip()) <= 100):
            send_message(chat_id, "● Введи целое число от <code>1</code> до <code>100</code>.")
            return True
        data["winners"] = int(text.strip())
        st["step"] = "channels"
        send_message(
            chat_id,
            "● Шаг 4/4 — <b>Обязательные каналы/чаты</b>\n"
            "Отправь <code>@channel1 @channel2</code> (или ссылки <code>t.me/...</code>), либо <code>-</code> если без условий.\n\n"
            "<i>Чтобы проверка подписки работала, добавь этого бота админом в каждый канал.</i>",
        )
        return True

    if step == "gift_uid":
        if not text.strip().isdigit():
            send_message(chat_id, "● Введи числовой Telegram <code>user_id</code> получателя (или /cancel).")
            return True
        data["user_id"] = int(text.strip())
        ADMIN_STATES.pop(user_id, None)
        ADMIN_STATES[user_id] = {"step": "gift_pick", "data": data}
        send_message(
            chat_id,
            f"● <b>ВЫДАЧА ПОДАРКА</b> → <code>{data['user_id']}</code>\n\nШаг 2/5 — выбери подарок:",
            reply_markup=kb([
                [btn("Девочка смерть", callback_data="gift_type:death_girl"), btn("YES!", callback_data="gift_type:yes_meme")],
                [btn("Ларп Авард (Олдам)", callback_data="gift_type:larp_award")],
                [btn("Смерть (НГ)", callback_data="gift_type:santa_death_girl"), btn("Кактус (НГ)", callback_data="gift_type:santa_kaktus")],
                [btn("Отмена", callback_data="adm_home")],
            ]),
        )
        return True

    if step == "gift_manage_uid":
        if not text.strip().isdigit():
            send_message(chat_id, "● Введи числовой Telegram <code>user_id</code> аккаунта (или /cancel).")
            return True
        target_uid = int(text.strip())
        ADMIN_STATES.pop(user_id, None)
        t, markup = render_user_gifts_menu(target_uid)
        send_message(chat_id, t, reply_markup=markup)
        return True

    if step == "gift_edit_from":
        gid = int(data["gift_id"])
        val = text.strip()[:64]
        if not val:
            send_message(chat_id, "● Введи непустую подпись «От кого» (или /cancel).")
            return True
        ADMIN_STATES.pop(user_id, None)
        updated, err = update_gift_attrs_db(gid, from_name=val)
        if err or not updated:
            send_message(chat_id, f"● Ошибка: {html.escape(err or 'не найден')}", reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts")]]))
            return True
        t, markup = render_gift_edit_menu(gid)
        send_message(chat_id, "✓ <b>Подпись «От кого» обновлена!</b>\n\n" + t, reply_markup=markup)
        return True

    if step == "badge_uid":
        if not text.strip().isdigit():
            send_message(chat_id, "● Введи числовой Telegram <code>user_id</code> (или /cancel).")
            return True
        uid = int(text.strip())
        ADMIN_STATES.pop(user_id, None)
        send_message(
            chat_id,
            f"● <b>БЕЙДЖ САППОРТЕРУ</b> → <code>{uid}</code>\n\nВыбери бейдж:",
            reply_markup=kb([
                [btn("plugin (разраб)", callback_data=f"bdg_set:{uid}:plugin"), btn("artist (художник)", callback_data=f"bdg_set:{uid}:artist")],
                [btn("app (команда)", callback_data=f"bdg_set:{uid}:app"), btn("Снять бейдж", callback_data=f"bdg_set:{uid}:none")],
                [btn("← Панель", callback_data="adm_home")],
            ]),
        )
        return True

    if step == "channels":
        raw = text.strip()
        channels = parse_channels_input(raw)
        if raw not in ("-", "0", "нет", "none", "skip") and not channels:
            send_message(chat_id, "● Не распознал ни одного канала. Формат: <code>@username</code> или <code>-100...</code>, либо <code>-</code> без условий.")
            return True
        ADMIN_STATES.pop(user_id, None)
        gid, code = create_giveaway(
            data["title"], data["description"], data["winners"], channels, user_id
        )
        gw = get_giveaway_by_id(gid)
        adm_text, adm_kb = render_admin_giveaway(gid)
        send_message(chat_id, "✓ <b>Розыгрыш создан.</b>\n\n" + adm_text, reply_markup=adm_kb)
        post_text, post_kb = render_channel_post(gw)
        send_message(chat_id, "<i>Готовый пост для пересылки в канал:</i>")
        send_message(chat_id, post_text, reply_markup=post_kb)
        return True

    return False


def handle_message(msg):
    chat = msg.get("chat") or {}
    chat_id = chat.get("id")
    chat_type = chat.get("type", "")
    user = msg.get("from") or {}
    user_id = user.get("id")
    if not chat_id or not user_id:
        return

    # Only handle commands & interactive state in private chats
    if chat_type != "private":
        return

    # Variant 1 self-update: document upload strictly from ADMIN_ID
    if "document" in msg:
        if is_admin(user_id):
            handle_admin_document(chat_id, user_id, msg["document"])
        return

    text = (msg.get("text") or "").strip()
    if not text:
        return

    if text.startswith("/id"):
        send_message(chat_id, f"● Твой Telegram ID: <code>{int(user_id)}</code>")
        return

    if text.startswith("/reports"):
        if not is_tester(user_id):
            send_message(chat_id, "● Команда доступна только админу и тестерам.")
            return
        parts = text.split()
        hrs = 24
        if len(parts) > 1 and parts[1].isdigit():
            hrs = max(1, min(720, int(parts[1])))
        send_bug_digest_to([chat_id], since_hours=hrs, skip_if_empty=False)
        return

    if text.startswith("/testers") and is_admin(user_id):
        rows = get_tester_ids()
        if not rows:
            send_message(chat_id, "● Список тестеров пуст.")
        else:
            body = "\n".join(f"• <code>{tid}</code>" + (f" — {html.escape(note)}" if note else "") for tid, note in rows)
            send_message(chat_id, f"● <b>ТЕСТЕРЫ</b> (суточный дайджест в {DIGEST_HOUR_MSK}:00 МСК)\n\n{body}")
        return

    if text.startswith("/addtester") and is_admin(user_id):
        parts = text.split(maxsplit=2)
        if len(parts) < 2 or not parts[1].isdigit():
            send_message(chat_id, "Формат: <code>/addtester 123456789 имя</code>")
            return
        tid = int(parts[1])
        note = parts[2].strip()[:80] if len(parts) > 2 else ""
        with get_conn() as conn:
            conn.execute(
                "INSERT INTO testers (user_id, note) VALUES (?, ?) "
                "ON CONFLICT(user_id) DO UPDATE SET note = excluded.note",
                (tid, note),
            )
            conn.commit()
        send_message(chat_id, f"✓ Добавил тестера <code>{tid}</code> ({html.escape(note or 'beta')}).")
        return

    if text.startswith("/deltester") and is_admin(user_id):
        parts = text.split()
        if len(parts) < 2 or not parts[1].isdigit():
            send_message(chat_id, "Формат: <code>/deltester 123456789</code>")
            return
        tid = int(parts[1])
        with get_conn() as conn:
            conn.execute("DELETE FROM testers WHERE user_id = ?", (tid,))
            conn.commit()
        send_message(chat_id, f"✓ Удалил тестера <code>{tid}</code>.")
        return

    if text.startswith("/start"):
        parts = text.split(maxsplit=1)
        payload = parts[1].strip() if len(parts) > 1 else ""
        if payload.startswith("gw_"):
            code = payload[3:].strip()
            gw = get_giveaway_by_code(code)
            if not gw:
                send_message(chat_id, "● Розыгрыш не найден или был удалён.")
                return
            t, markup = render_user_giveaway(gw, user_id)
            send_message(chat_id, t, reply_markup=markup)
            return
        greeting = (
            "● <b>NOTHINGGRAM BOT</b>\n\n"
            "Бот для розыгрышей и наград NothingGram.\n"
            "Чтобы поучаствовать — перейди по ссылке конкретного розыгрыша."
        )
        rows = []
        if is_admin(user_id):
            rows.append([btn("⚙ Панель администратора", callback_data="adm_home")])
        send_message(chat_id, greeting, reply_markup=kb(rows) if rows else None)
        return

    if text.startswith("/cancel") and is_admin(user_id):
        ADMIN_STATES.pop(user_id, None)
        PENDING_UPDATES.pop(user_id, None)
        send_message(chat_id, "● Отменено.", reply_markup=kb([[btn("Панель администратора", callback_data="adm_home")]]))
        return

    if text.startswith("/admin") or text.startswith("/update"):
        if not is_admin(user_id):
            send_message(chat_id, "● Доступ только для администратора.")
            return
        if text.startswith("/update"):
            send_message(
                chat_id,
                f"● <b>ОБНОВЛЕНИЕ БОТА</b> (сейчас <code>v{BOT_VERSION}</code>)\n\n"
                "Просто отправь сюда новый файл <code>nothinggram_bot.py</code> документом.\n"
                "Бот проверит синтаксис, сохранит <code>.bak</code>, спросит подтверждение и сам перезапустится.",
                reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
            )
            return
        t, markup = render_admin_home()
        send_message(chat_id, t, reply_markup=markup)
        return

    if is_admin(user_id) and handle_wizard_step(chat_id, user_id, text):
        return


def handle_callback(cb):
    cb_id = cb.get("id")
    data = str(cb.get("data") or "")
    user = cb.get("from") or {}
    user_id = int(user.get("id") or 0)
    msg = cb.get("message") or {}
    chat_id = (msg.get("chat") or {}).get("id")
    message_id = msg.get("message_id")
    if not cb_id or not user_id or not chat_id or not message_id:
        return

    # --- Public giveaway callbacks ---
    if data.startswith("gw_noop:"):
        answer_callback(cb_id, "Ты уже участвуешь в этом розыгрыше.")
        return

    if data.startswith("gw_refresh:"):
        code = data.split(":", 1)[1]
        gw = get_giveaway_by_code(code)
        if not gw:
            answer_callback(cb_id, "Розыгрыш не найден.", show_alert=True)
            return
        t, markup = render_user_giveaway(gw, user_id)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id, "Обновлено.")
        return

    if data.startswith("gw_join:"):
        code = data.split(":", 1)[1]
        gw = get_giveaway_by_code(code)
        if not gw:
            answer_callback(cb_id, "Розыгрыш не найден.", show_alert=True)
            return
        if gw["status"] != "active":
            answer_callback(cb_id, "Розыгрыш уже завершён.", show_alert=True)
            t, markup = render_user_giveaway(gw, user_id)
            edit_message(chat_id, message_id, t, reply_markup=markup)
            return
        if has_entered(gw["id"], user_id):
            answer_callback(cb_id, "Ты уже участвуешь ✓")
            t, markup = render_user_giveaway(gw, user_id)
            edit_message(chat_id, message_id, t, reply_markup=markup)
            return
        channels = json.loads(gw["required_channels"] or "[]")
        if channels:
            ok, missing, errors = check_user_subscriptions(user_id, channels)
            if errors:
                answer_callback(cb_id, "Не удалось проверить подписку. Проверь права бота в канале.", show_alert=True)
                return
            if not ok:
                answer_callback(cb_id, "Сначала подпишись: " + ", ".join(missing), show_alert=True)
                return
        added = add_entry(gw["id"], user)
        answer_callback(cb_id, "Готово! Ты в списке участников ✓" if added else "Ты уже участвуешь ✓", show_alert=added)
        t, markup = render_user_giveaway(gw, user_id)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        return

    # --- Admin-only callbacks ---
    if data.startswith("adm_"):
        if not is_admin(user_id):
            answer_callback(cb_id, "Нет доступа.", show_alert=True)
            return

    if data == "adm_gifts":
        recent = list_recent_gifts(8)
        lines = ["● <b>ПОДАРКИ NOTHINGGRAM</b>\n"]
        rows = [
            [btn("● ВЫДАТЬ ПОДАРОК", callback_data="adm_gift_new")],
            [btn("● НАСТРОИТЬ / УДАЛИТЬ ПО USER_ID", callback_data="adm_gift_manage")],
            [btn("● NGF-скрипт (массово + пример)", callback_data="adm_ngf_help")],
        ]
        if recent:
            lines.append("Последние выданные (нажми для настройки/удаления):")
            for r in recent:
                serial = f"#{int(r['issue_number']):06d}"
                lines.append(f"• <code>{serial}</code> {html.escape(r['title'])} → <code>{int(r['user_id'])}</code> ({html.escape(r['glow'])}/{html.escape(r['bg'])}/{html.escape(r['pattern'])})")
                rows.append([btn(f"{serial} {r['title'][:18]} · {int(r['user_id'])}", callback_data=f"adm_gift_view:{int(r['id'])}")])
        else:
            lines.append("<i>Пока ничего не выдано.</i>")
        rows.append([btn("← Панель", callback_data="adm_home")])
        edit_message(chat_id, message_id, "\n".join(lines), reply_markup=kb(rows))
        answer_callback(cb_id)
        return

    if data == "adm_gift_manage":
        ADMIN_STATES[user_id] = {"step": "gift_manage_uid", "data": {}}
        edit_message(
            chat_id, message_id,
            "● <b>УПРАВЛЕНИЕ ПОДАРКАМИ</b>\n\nОтправь числовой Telegram <code>user_id</code> аккаунта, чтобы настроить свечение/фон/узор/подпись/орбиту или удалить подарок (или /cancel).\n\n<i>Тип подарка и номер выпуска изменить нельзя.</i>",
            reply_markup=kb([[btn("Отмена", callback_data="adm_gifts")]]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_gift_user:"):
        target_uid = int(data.split(":", 1)[1])
        t, markup = render_user_gifts_menu(target_uid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id)
        return

    if data.startswith("adm_gift_view:"):
        gid = int(data.split(":", 1)[1])
        t, markup = render_gift_detail(gid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id)
        return

    if data.startswith("adm_gift_edit:"):
        gid = int(data.split(":", 1)[1])
        t, markup = render_gift_edit_menu(gid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id)
        return

    if data.startswith("adm_ge_glow:"):
        gid = int(data.split(":", 1)[1])
        edit_message(
            chat_id, message_id,
            "● <b>СВЕЧЕНИЕ ПОДАРКА</b>\nВыбери новый цвет свечения:",
            reply_markup=kb([
                [btn("Nothing Red", callback_data=f"adm_ges_glow:{gid}:nothing_red"), btn("Чёрный", callback_data=f"adm_ges_glow:{gid}:black")],
                [btn("Серебро", callback_data=f"adm_ges_glow:{gid}:silver"), btn("Золото", callback_data=f"adm_ges_glow:{gid}:gold")],
                [btn("← Назад", callback_data=f"adm_gift_edit:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_ge_bg:"):
        gid = int(data.split(":", 1)[1])
        edit_message(
            chat_id, message_id,
            "● <b>ФОН ПОДАРКА</b>\nВыбери новый фон плитки:",
            reply_markup=kb([
                [btn("Обсидиан", callback_data=f"adm_ges_bg:{gid}:obsidian"), btn("Бордо", callback_data=f"adm_ges_bg:{gid}:crimson"), btn("Полночь", callback_data=f"adm_ges_bg:{gid}:midnight")],
                [btn("Графит", callback_data=f"adm_ges_bg:{gid}:slate"), btn("Изумруд", callback_data=f"adm_ges_bg:{gid}:emerald"), btn("Янтарь", callback_data=f"adm_ges_bg:{gid}:amber")],
                [btn("Слива", callback_data=f"adm_ges_bg:{gid}:plum"), btn("Снег", callback_data=f"adm_ges_bg:{gid}:snow"), btn("Прозрачный ★", callback_data=f"adm_ges_bg:{gid}:transparent")],
                [btn("← Назад", callback_data=f"adm_gift_edit:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_ge_pat:"):
        gid = int(data.split(":", 1)[1])
        edit_message(
            chat_id, message_id,
            "● <b>УЗОР НА ФОНЕ</b>\nВыбери новый узор:",
            reply_markup=kb([
                [btn("Молнии", callback_data=f"adm_ges_pat:{gid}:lightning"), btn("Звёзды", callback_data=f"adm_ges_pat:{gid}:stars"), btn("Точки", callback_data=f"adm_ges_pat:{gid}:dots")],
                [btn("Ромбы", callback_data=f"adm_ges_pat:{gid}:diamonds"), btn("Сердца", callback_data=f"adm_ges_pat:{gid}:hearts"), btn("Снежинки", callback_data=f"adm_ges_pat:{gid}:snow")],
                [btn("Без узора ★", callback_data=f"adm_ges_pat:{gid}:none"), btn("Дубликаты ★★", callback_data=f"adm_ges_pat:{gid}:echo")],
                [btn("← Назад", callback_data=f"adm_gift_edit:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_ge_from:"):
        gid = int(data.split(":", 1)[1])
        ADMIN_STATES[user_id] = {"step": "gift_edit_from", "data": {"gift_id": gid}}
        edit_message(
            chat_id, message_id,
            "● <b>ПОДПИСЬ «ОТ КОГО»</b>\nОтправь текст до 64 символов (или /cancel):",
            reply_markup=kb([[btn("Отмена", callback_data=f"adm_gift_edit:{gid}")]]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_ge_eq:"):
        gid = int(data.split(":", 1)[1])
        cur = get_gift_by_id_db(gid)
        if not cur:
            answer_callback(cb_id, "Подарок не найден.", show_alert=True)
            return
        updated, err = update_gift_attrs_db(gid, equipped=(not bool(cur["equipped"])))
        if err or not updated:
            answer_callback(cb_id, err or "Ошибка.", show_alert=True)
            return
        t, markup = render_gift_edit_menu(gid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id, "Надет на орбиту!" if updated["equipped"] else "Снят с орбиты.")
        return

    if data.startswith("adm_ges_glow:") or data.startswith("adm_ges_bg:") or data.startswith("adm_ges_pat:"):
        prefix, gid_s, val = data.split(":", 2)
        gid = int(gid_s)
        kw = {"glow": val} if prefix == "adm_ges_glow" else ({"bg": val} if prefix == "adm_ges_bg" else {"pattern": val})
        updated, err = update_gift_attrs_db(gid, **kw)
        if err or not updated:
            answer_callback(cb_id, err or "Ошибка.", show_alert=True)
            return
        t, markup = render_gift_edit_menu(gid)
        edit_message(chat_id, message_id, "✓ <b>Сохранено!</b>\n\n" + t, reply_markup=markup)
        answer_callback(cb_id, f"Обновлено: {val}")
        return

    if data.startswith("adm_gift_del_ask:"):
        gid = int(data.split(":", 1)[1])
        r = get_gift_by_id_db(gid)
        if not r:
            answer_callback(cb_id, "Подарок не найден.", show_alert=True)
            return
        serial = f"#{int(r['issue_number']):06d}"
        edit_message(
            chat_id, message_id,
            f"● <b>УДАЛИТЬ ПОДАРОК?</b>\n\n<b>{html.escape(r['title'])}</b> <code>{serial}</code>\nАккаунт: <code>{int(r['user_id'])}</code>\n\nЭто действие удалит запись из базы.",
            reply_markup=kb([
                [btn("● Да, удалить", callback_data=f"adm_gift_del_yes:{gid}")],
                [btn("Отмена", callback_data=f"adm_gift_view:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_gift_del_yes:"):
        gid = int(data.split(":", 1)[1])
        deleted = delete_gift_db(gid)
        if not deleted:
            answer_callback(cb_id, "Уже удалён.", show_alert=True)
            return
        target_uid = int(deleted["user_id"])
        t, markup = render_user_gifts_menu(target_uid)
        edit_message(
            chat_id, message_id,
            f"✓ Удалён <b>{html.escape(deleted['title'])}</b> <code>#{int(deleted['issue_number']):06d}</code>.\n\n" + t,
            reply_markup=markup,
        )
        answer_callback(cb_id, "Подарок удалён.")
        return

    if data == "adm_ngf_help":
        send_ngf_example_document(chat_id)
        edit_message(
            chat_id, message_id,
            "● <b>NGF (Nothing Gift Script v1)</b>\n\n"
            "Скинь файл <code>*.ngf</code> сюда документом — бот проверит все строки, покажет превью и по кнопке выполнит одной транзакцией.\n\n"
            "<b>Команды:</b>\n"
            "• <code>NOTIFY on|off</code> — слать ли ЛС\n"
            "• <code>MODE dryrun|apply</code> — проверка или запуск\n"
            "• <code>ONCE_KEY my_batch</code> — защита от повтора\n"
            "• <code>PRESET name glow=... bg=... pattern=... from=\"...\"</code>\n"
            "• <code>GRANT type TO id1,id2 USE name</code> (или <code>glow=random</code>)\n"
            "• <code>EDIT gift_id glow=... bg=... pattern=... from=\"...\" equip=yes</code>\n"
            "• <code>DELETE gift_id</code> / <code>DELETE_ALL type FROM id1,id2</code>\n"
            "• <code>BADGE plugin|artist|app|none TO id1,id2 caption=\"...\"</code>\n\n"
            "<i>Готовый <code>example.ngf</code> отправлен ниже.</i>",
            reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts"), btn("Панель", callback_data="adm_home")]]),
        )
        answer_callback(cb_id)
        return

    if data == "adm_ngf_cancel":
        PENDING_NGF.pop(user_id, None)
        edit_message(chat_id, message_id, "● NGF-скрипт отменён.", reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts")]]))
        answer_callback(cb_id)
        return

    if data == "adm_ngf_run":
        batch = PENDING_NGF.pop(user_id, None)
        if not batch:
            answer_callback(cb_id, "Скрипт устарел — отправь файл заново.", show_alert=True)
            return
        edit_message(chat_id, message_id, f"● Выполняю <code>{len(batch['ops'])}</code> операций из <code>{html.escape(batch['filename'])}</code>…")
        answer_callback(cb_id, "Запускаю…")
        ok, err, res = execute_ngf_batch(batch, batch["filename"])
        if not ok:
            edit_message(
                chat_id, message_id,
                f"● <b>ОШИБКА — ТРАНЗАКЦИЯ ОТКАЧЕНА</b>\n<code>{html.escape(err or 'error')}</code>",
                reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts")]]),
            )
            return
        d = res["done"]
        preview = "\n".join(html.escape(x) for x in res["issued_log"][:18])
        if len(res["issued_log"]) > 18:
            preview += f"\n<i>…и ещё {len(res['issued_log']) - 18} строк.</i>"
        dm_line = f"• ЛС отправлено: <code>{res['notified']}/{res['notify_total']}</code>\n" if batch.get("notify") else ""
        edit_message(
            chat_id, message_id,
            f"✓ <b>NGF ВЫПОЛНЕН</b> (<code>{html.escape(batch['filename'])}</code>)\n\n"
            f"• GRANT: <code>{d['GRANT']}</code> · EDIT: <code>{d['EDIT']}</code> · BADGE: <code>{d['BADGE']}</code>\n"
            f"• DELETE: <code>{d['DELETE']}</code> · DELETE_ALL: <code>{d['DELETE_ALL']}</code> (всего -{res['deleted_total']})\n"
            f"{dm_line}\n{preview}",
            reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts"), btn("Панель", callback_data="adm_home")]]),
        )
        return

    if data == "adm_gift_new":
        ADMIN_STATES[user_id] = {"step": "gift_uid", "data": {}}
        edit_message(
            chat_id, message_id,
            "● <b>ВЫДАЧА ПОДАРКА</b>\n\nШаг 1/5 — отправь числовой Telegram <code>user_id</code> получателя (или /cancel).",
            reply_markup=kb([[btn("Отмена", callback_data="adm_gifts")]]),
        )
        answer_callback(cb_id)
        return

    if data == "adm_badges":
        ADMIN_STATES[user_id] = {"step": "badge_uid", "data": {}}
        edit_message(
            chat_id, message_id,
            "● <b>БЕЙДЖИ САППОРТЕРАМ</b>\n\nОтправь числовой Telegram <code>user_id</code>, чтобы выдать или снять бейдж (или /cancel).",
            reply_markup=kb([[btn("Отмена", callback_data="adm_home")]]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("bdg_set:"):
        if not is_admin(user_id):
            answer_callback(cb_id, "Нет доступа.", show_alert=True)
            return
        _, uid_s, btype = data.split(":", 2)
        act = set_supporter_badge_db(int(uid_s), btype)
        edit_message(
            chat_id, message_id,
            f"✓ Бейдж для <code>{html.escape(uid_s)}</code>: <code>{html.escape(btype)}</code> ({act}).",
            reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
        )
        answer_callback(cb_id, "Готово!")
        return

    if data.startswith("gift_type:") or data.startswith("gift_glow:") or data.startswith("gift_bg:") or data.startswith("gift_pat:"):
        if not is_admin(user_id):
            answer_callback(cb_id, "Нет доступа.", show_alert=True)
            return
        st = ADMIN_STATES.get(user_id)
        if not st or "user_id" not in st.get("data", {}):
            answer_callback(cb_id, "Сессия выдачи устарела — начни заново.", show_alert=True)
            return
        gdata = st["data"]
        if data.startswith("gift_type:"):
            gdata["gift_type"] = data.split(":", 1)[1]
            edit_message(
                chat_id, message_id,
                f"● <b>ВЫДАЧА ПОДАРКА</b> → <code>{gdata['user_id']}</code>\nПодарок: <code>{html.escape(gdata['gift_type'])}</code>\n\nШаг 3/5 — выбери свечение (полу-дым):",
                reply_markup=kb([
                    [btn("Nothing Red", callback_data="gift_glow:nothing_red"), btn("Чёрный", callback_data="gift_glow:black")],
                    [btn("Серебро", callback_data="gift_glow:silver"), btn("Золото", callback_data="gift_glow:gold")],
                    [btn("Отмена", callback_data="adm_gifts")],
                ]),
            )
        elif data.startswith("gift_glow:"):
            gdata["glow"] = data.split(":", 1)[1]
            edit_message(
                chat_id, message_id,
                f"● <b>ВЫДАЧА ПОДАРКА</b> → <code>{gdata['user_id']}</code>\nСвечение: <code>{html.escape(gdata['glow'])}</code>\n\nШаг 4/5 — выбери фон плитки:",
                reply_markup=kb([
                    [btn("Обсидиан", callback_data="gift_bg:obsidian"), btn("Бордо", callback_data="gift_bg:crimson"), btn("Полночь", callback_data="gift_bg:midnight")],
                    [btn("Графит", callback_data="gift_bg:slate"), btn("Изумруд", callback_data="gift_bg:emerald"), btn("Янтарь", callback_data="gift_bg:amber")],
                    [btn("Слива", callback_data="gift_bg:plum"), btn("Снег", callback_data="gift_bg:snow"), btn("Прозрачный ★", callback_data="gift_bg:transparent")],
                    [btn("Отмена", callback_data="adm_gifts")],
                ]),
            )
        elif data.startswith("gift_bg:"):
            gdata["bg"] = data.split(":", 1)[1]
            edit_message(
                chat_id, message_id,
                f"● <b>ВЫДАЧА ПОДАРКА</b> → <code>{gdata['user_id']}</code>\nФон: <code>{html.escape(gdata['bg'])}</code>\n\nШаг 5/5 — выбери узор на фоне:",
                reply_markup=kb([
                    [btn("Молнии", callback_data="gift_pat:lightning"), btn("Звёзды", callback_data="gift_pat:stars"), btn("Точки", callback_data="gift_pat:dots")],
                    [btn("Ромбы", callback_data="gift_pat:diamonds"), btn("Сердца", callback_data="gift_pat:hearts"), btn("Снежинки", callback_data="gift_pat:snow")],
                    [btn("Без узора ★", callback_data="gift_pat:none"), btn("Дубликаты ★★", callback_data="gift_pat:echo")],
                    [btn("Отмена", callback_data="adm_gifts")],
                ]),
            )
        elif data.startswith("gift_pat:"):
            gdata["pattern"] = data.split(":", 1)[1]
            ADMIN_STATES.pop(user_id, None)
            gid, title, issue_num = grant_gift_db(
                gdata["user_id"], gdata["gift_type"], gdata["glow"], gdata["bg"], gdata["pattern"], from_name="NothingGram", equip=True
            )
            serial = f"#{issue_num:06d}"
            send_message(
                gdata["user_id"],
                f"● <b>ТЕБЕ ПРИШЁЛ ПОДАРОК NOTHINGGRAM</b>\n\n"
                f"<b>{html.escape(title)}</b>  <code>{serial}</code>\n"
                f"• Свечение: <code>{html.escape(gdata['glow'])}</code>\n"
                f"• Фон: <code>{html.escape(gdata['bg'])}</code>\n"
                f"• Узор: <code>{html.escape(gdata['pattern'])}</code>\n\n"
                "Открой NothingGram v0.2.2+ — он уже на орбите вокруг аватарки!",
            )
            edit_message(
                chat_id, message_id,
                f"✓ <b>Подарок выдан!</b>\n\n"
                f"<b>{html.escape(title)}</b> <code>{serial}</code> → <code>{gdata['user_id']}</code>\n"
                f"• Свечение: <code>{html.escape(gdata['glow'])}</code>\n"
                f"• Фон: <code>{html.escape(gdata['bg'])}</code>\n"
                f"• Узор: <code>{html.escape(gdata['pattern'])}</code>",
                reply_markup=kb([[btn("← К подаркам", callback_data="adm_gifts"), btn("Панель", callback_data="adm_home")]]),
            )
        answer_callback(cb_id)
        return

    if data == "adm_home":
        ADMIN_STATES.pop(user_id, None)
        t, markup = render_admin_home()
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id)
        return

    if data == "adm_new":
        ADMIN_STATES[user_id] = {"step": "title", "data": {}}
        edit_message(
            chat_id, message_id,
            "● <b>НОВЫЙ РОЗЫГРЫШ</b>\n\n"
            "Шаг 1/4 — <b>Название</b>\nОтправь название розыгрыша (или /cancel).",
            reply_markup=kb([[btn("Отмена", callback_data="adm_home")]]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_list:"):
        status = data.split(":", 1)[1]
        items = list_giveaways(status=status, limit=15)
        title = "АКТИВНЫЕ РОЗЫГРЫШИ" if status == "active" else "ЗАВЕРШЁННЫЕ РОЗЫГРЫШИ"
        rows = []
        for gw in items:
            cnt = count_entries(gw["id"])
            rows.append([btn(f"{gw['title'][:28]} ({cnt})", callback_data=f"adm_gw:{gw['id']}")])
        rows.append([btn("← Панель", callback_data="adm_home")])
        body = f"● <b>{title}</b>\n\n" + ("Выбери розыгрыш:" if items else "<i>Пока пусто.</i>")
        edit_message(chat_id, message_id, body, reply_markup=kb(rows))
        answer_callback(cb_id)
        return

    if data.startswith("adm_gw:"):
        gid = int(data.split(":", 1)[1])
        t, markup = render_admin_giveaway(gid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id)
        return

    if data.startswith("adm_post:"):
        gid = int(data.split(":", 1)[1])
        gw = get_giveaway_by_id(gid)
        if not gw:
            answer_callback(cb_id, "Не найден.", show_alert=True)
            return
        post_text, post_kb = render_channel_post(gw)
        send_message(chat_id, post_text, reply_markup=post_kb)
        answer_callback(cb_id, "Пост отправлен ниже — перешли его в канал.")
        return

    if data.startswith("adm_draw_ask:"):
        gid = int(data.split(":", 1)[1])
        gw = get_giveaway_by_id(gid)
        if not gw:
            answer_callback(cb_id, "Не найден.", show_alert=True)
            return
        cnt = count_entries(gid)
        edit_message(
            chat_id, message_id,
            f"● <b>ЗАВЕРШИТЬ И РАЗЫГРАТЬ?</b>\n\n"
            f"<b>{html.escape(gw['title'])}</b>\n"
            f"Участников: <code>{cnt}</code> · Победителей: <code>{int(gw['winners_count'])}</code>\n\n"
            "Победителям придёт личное сообщение от бота (если не заблокировали его).",
            reply_markup=kb([
                [btn("● ДА, ВЫБРАТЬ ПОБЕДИТЕЛЕЙ", callback_data=f"adm_draw_yes:{gid}")],
                [btn("Отмена", callback_data=f"adm_gw:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_draw_yes:"):
        gid = int(data.split(":", 1)[1])
        gw, winners, err = finish_giveaway_and_pick(gid)
        if err and not winners:
            answer_callback(cb_id, err, show_alert=True)
            return
        # Notify winners softly
        notified = 0
        for w in winners:
            res = send_message(
                int(w["user_id"]),
                f"● <b>ТЫ ПОБЕДИЛ В РОЗЫГРЫШЕ</b>\n\n"
                f"<b>{html.escape(gw['title'])}</b>\n"
                + (html.escape(gw["description"]) + "\n" if gw["description"] else "")
                + f"\nМесто: <code>#{int(w['rank'])}</code>\nАдминистратор скоро свяжется для выдачи приза.",
            )
            if res.get("ok"):
                notified += 1
        t, markup = render_admin_giveaway(gid)
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id, f"Готово! Уведомлено победителей: {notified}/{len(winners)}", show_alert=True)
        return

    if data.startswith("adm_del_ask:"):
        gid = int(data.split(":", 1)[1])
        gw = get_giveaway_by_id(gid)
        if not gw:
            answer_callback(cb_id, "Не найден.", show_alert=True)
            return
        edit_message(
            chat_id, message_id,
            f"● <b>УДАЛИТЬ РОЗЫГРЫШ?</b>\n\n<b>{html.escape(gw['title'])}</b>\nВсе заявки участников будут удалены.",
            reply_markup=kb([
                [btn("Да, удалить", callback_data=f"adm_del_yes:{gid}")],
                [btn("Отмена", callback_data=f"adm_gw:{gid}")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data.startswith("adm_del_yes:"):
        gid = int(data.split(":", 1)[1])
        delete_giveaway(gid)
        t, markup = render_admin_home()
        edit_message(chat_id, message_id, t, reply_markup=markup)
        answer_callback(cb_id, "Удалено.")
        return

    if data == "adm_update_info":
        edit_message(
            chat_id, message_id,
            f"● <b>ОБНОВЛЕНИЕ БОТА И СЕРВЕРА</b>\n\n"
            f"Версия бота: <code>v{BOT_VERSION}</code>\n"
            f"Лимит файла: <code>{MAX_UPDATE_BYTES // 1024} КБ</code>\n\n"
            "Просто кинь документом прямо сюда любой из файлов:\n"
            "• <code>nothinggram_bot.py</code> — сам бот (рестарт + автооткат)\n"
            "• <code>nothinggram_badge_server.py</code> — API сервер (рестарт + health-check + автооткат)\n"
            "• <code>runner.py</code> — супервизор (применится после рестарта контейнера)\n\n"
            "Проверю синтаксис через <code>py_compile</code>, покажу SHA-256 и попрошу подтверждение.",
            reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
        )
        answer_callback(cb_id)
        return

    if data == "adm_upd_cancel":
        meta = PENDING_UPDATES.pop(user_id, None)
        p = (meta or {}).get("staging_path") or STAGING_PATH
        if os.path.exists(p):
            try:
                os.remove(p)
            except OSError:
                pass
        edit_message(chat_id, message_id, "● Обновление отменено.", reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]))
        answer_callback(cb_id)
        return

    if data == "adm_upd_confirm":
        ok, meta, err = apply_staged_update(chat_id, user_id)
        if not ok:
            answer_callback(cb_id, err, show_alert=True)
            return
        fname = meta["filename"]
        if meta["restart"] == "bot":
            ver = meta.get("version") or "updated"
            edit_message(chat_id, message_id, f"● Применяю обновление бота <code>v{html.escape(ver)}</code> и перезапускаюсь…")
            answer_callback(cb_id, "Перезапуск…")
            print(f"[Bot] Applying update -> v{ver}, exiting {RESTART_EXIT_CODE}", flush=True)
            sys.exit(RESTART_EXIT_CODE)
        if meta["restart"] == "api":
            edit_message(chat_id, message_id, f"● Заменил <code>{html.escape(fname)}</code>, перезапускаю API и проверяю health…")
            answer_callback(cb_id, "Перезапуск API…")
            killed = _restart_api_process()
            if not killed:
                edit_message(
                    chat_id, message_id,
                    f"● <code>{html.escape(fname)}</code> заменён (SHA-256 <code>{meta['sha256'][:16]}…</code>), "
                    "но процесс API не найден в <code>/proc</code> — перезапусти контейнер в панели.",
                    reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
                )
                return
            healthy, payload = _check_api_health(timeout_sec=12)
            if healthy:
                eq = payload.get("equipped") or {}
                fmt = "массив (новый)" if any(isinstance(v, list) for v in eq.values()) or not eq else "старый dict"
                edit_message(
                    chat_id, message_id,
                    f"● <b>API ОБНОВЛЁН И РАБОТАЕТ</b>\n\n"
                    f"• Файл: <code>{html.escape(fname)}</code>\n"
                    f"• SHA-256: <code>{meta['sha256'][:16]}…</code>\n"
                    f"• Перезапущено PID: <code>{', '.join(map(str, killed))}</code>\n"
                    f"• Health: <code>OK (200)</code> · формат: <code>{fmt}</code>",
                    reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
                )
            else:
                bak_path = meta["target_path"] + ".bak"
                if os.path.exists(bak_path):
                    shutil.copy2(bak_path, meta["target_path"])
                    _restart_api_process()
                edit_message(
                    chat_id, message_id,
                    f"● <b>АВТО-ОТКАТ API</b>\nНовая версия <code>{html.escape(fname)}</code> не ответила за 12 сек.\n"
                    "Восстановлен прежний файл из <code>.bak</code>.",
                    reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
                )
            return
        edit_message(
            chat_id, message_id,
            f"● <b>ФАЙЛ ОБНОВЛЁН</b>\n\n"
            f"• Файл: <code>{html.escape(fname)}</code>\n"
            f"• SHA-256: <code>{meta['sha256'][:16]}…</code>\n"
            "• Применится при следующем перезапуске контейнера.",
            reply_markup=kb([[btn("← Панель", callback_data="adm_home")]]),
        )
        answer_callback(cb_id, "Готово!")
        return

    if data == "adm_restart_ask":
        edit_message(
            chat_id, message_id,
            "● <b>ПЕРЕЗАПУСТИТЬ БОТА?</b>\nОбычно поднимается за 1–2 секунды.",
            reply_markup=kb([
                [btn("● Перезапустить", callback_data="adm_restart_yes")],
                [btn("Отмена", callback_data="adm_home")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data == "adm_restart_yes":
        edit_message(chat_id, message_id, "● Перезапускаюсь…")
        answer_callback(cb_id)
        sys.exit(RESTART_EXIT_CODE)

    if data == "adm_rollback_ask":
        edit_message(
            chat_id, message_id,
            "● <b>ОТКАТИТЬСЯ НА .BAK?</b>\nТекущий скрипт будет заменён резервной копией.",
            reply_markup=kb([
                [btn("● Откатить и перезапустить", callback_data="adm_rollback_yes")],
                [btn("Отмена", callback_data="adm_home")],
            ]),
        )
        answer_callback(cb_id)
        return

    if data == "adm_rollback_yes":
        if not os.path.exists(BAK_PATH):
            answer_callback(cb_id, "Нет файла .bak.", show_alert=True)
            return
        shutil.copy2(BAK_PATH, SCRIPT_PATH)
        with open(UPDATE_NOTIFY_FILE, "w", encoding="utf-8") as f:
            json.dump({"chat_id": int(chat_id), "version": "rollback", "sha256": "bak"}, f)
        edit_message(chat_id, message_id, "● Откатываюсь на .bak и перезапускаюсь…")
        answer_callback(cb_id)
        sys.exit(RESTART_EXIT_CODE)

    answer_callback(cb_id)


# ---------------------------------------------------------------------------
# Main long-polling loop
# ---------------------------------------------------------------------------

def main():
    global BOT_TOKEN, ADMIN_IDS, BOT_USERNAME
    BOT_TOKEN = load_bot_token()
    ADMIN_IDS = load_admin_ids()

    if not BOT_TOKEN:
        print("[Bot] Missing NG_BOT_TOKEN env or .bot_token file.", flush=True)
        sys.exit(1)

    init_db()

    me = tg_api("getMe", timeout=20)
    if not me.get("ok"):
        print(f"[Bot] getMe failed: {me}", flush=True)
        sys.exit(1)
    BOT_USERNAME = str((me.get("result") or {}).get("username") or "")
    print(f"[Bot] Started @{BOT_USERNAME} v{BOT_VERSION} admins={sorted(ADMIN_IDS)} db={DB_PATH}", flush=True)

    # Register minimal commands menu
    tg_api("setMyCommands", {"commands": [
        {"command": "start", "description": "Главная"},
        {"command": "id", "description": "Показать свой Telegram ID"},
        {"command": "admin", "description": "Панель администратора"},
    ]}, timeout=15)

    send_startup_notices()
    threading.Thread(target=daily_bug_digest_loop, name="daily-bug-digest", daemon=True).start()

    offset = 0
    while True:
        res = tg_api("getUpdates", {
            "offset": offset,
            "timeout": POLL_TIMEOUT_SEC,
            "allowed_updates": ["message", "callback_query"],
        }, timeout=POLL_TIMEOUT_SEC + 15)

        if not res.get("ok"):
            print(f"[Bot] getUpdates error: {res.get('description')}", flush=True)
            time.sleep(3)
            continue

        for upd in res.get("result") or []:
            offset = max(offset, int(upd.get("update_id", 0)) + 1)
            try:
                if "message" in upd:
                    handle_message(upd["message"])
                elif "callback_query" in upd:
                    handle_callback(upd["callback_query"])
            except SystemExit:
                raise
            except Exception as e:
                print(f"[Bot] Update handling error: {e}", flush=True)


if __name__ == "__main__":
    main()
