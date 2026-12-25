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
import shutil
import signal
import sqlite3
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BOT_VERSION = "1.3.0"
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
POLL_TIMEOUT_SEC = 30
START_TIME = time.time()

# In-memory admin wizard & staged update confirmation state
ADMIN_STATES = {}      # admin_id -> {"step": str, "data": dict}
PENDING_UPDATES = {}   # admin_id -> {"sha256": str, "size": int, "filename": str}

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


def handle_admin_document(chat_id, user_id, doc):
    raw_name = str(doc.get("file_name") or "").strip()
    filename = os.path.basename(raw_name).lower()
    if filename not in ALLOWED_UPDATE_FILES:
        allowed_list = ", ".join(f"<code>{k}</code>" for k in ALLOWED_UPDATE_FILES)
        send_message(
            chat_id,
            f"● Неизвестный файл <code>{html.escape(raw_name or '?')}</code>.\n"
            f"Можно обновлять только: {allowed_list}",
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
                [btn("Отмена", callback_data="adm_home")],
            ]),
        )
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
        if recent:
            lines.append("Последние выданные:")
            for r in recent:
                lines.append(f"• <code>#{int(r['issue_number']):06d}</code> {html.escape(r['title'])} → <code>{int(r['user_id'])}</code> ({html.escape(r['glow'])}/{html.escape(r['bg'])}/{html.escape(r['pattern'])})")
        else:
            lines.append("<i>Пока ничего не выдано.</i>")
        edit_message(
            chat_id, message_id, "\n".join(lines),
            reply_markup=kb([
                [btn("● ВЫДАТЬ ПОДАРОК", callback_data="adm_gift_new")],
                [btn("← Панель", callback_data="adm_home")],
            ]),
        )
        answer_callback(cb_id)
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
