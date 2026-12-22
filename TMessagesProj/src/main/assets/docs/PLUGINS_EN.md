# NothingGram Plugin SDK 🔴

Official, in-depth documentation for developing plugins for NothingGram.  
No heavyweight `BasePlugin` classes, no complex inheritance hierarchies, and no boilerplate: pure, concise Python with direct access to Telegram APIs and full Android application permissions.

---

## 1. Architecture & Philosophy

In NothingGram, plugins are engineered for simplicity and ultimate flexibility:
1. **Pure Python:** No class inheritance required. Simply `import nothinggram` and use decorators (`@nothinggram.on_send`, `@nothinggram.on_command`) or standalone functions.
2. **Full App Permissions:** Plugins run directly inside the NothingGram Android process via Chaquopy. They inherit all permissions granted to NothingGram: full unrestricted Internet access, local storage access, system clipboard, hardware vibrator, and internal Telegram services.
3. **Silent Networking:** Any network requests executed by a plugin (`urllib`, `requests`, `socket`) run **without any popup loading dialogs, spinners, or UI blocks**. Telegram only shows progress dialogs when Telegram's own UI requests them. Standard Python sockets execute completely silently.
4. **Built-in Concurrency:** With `@nothinggram.async_task` and `nothinggram.run_async()`, long-running network calls and complex computations run on background daemon threads without stuttering the chat interface.

---

## 2. Plugin Anatomy

A plugin is packaged as a standard ZIP archive with the `.nplug` file extension:

```
my_plugin.nplug (Standard ZIP archive)
├── metadata.json       # Required plugin manifest
├── plugin.py           # Main Python executable script
└── icon.png            # Optional display icon in settings
```

### 2.1. Manifest: metadata.json

Each plugin must include a valid `metadata.json` in the root of the archive:

```json
{
  "id": "magic_tools",
  "name": "Magic Tools 🔴",
  "version": "1.0.0",
  "author": "@kaktus_nothing",
  "author_url": "https://t.me/NothingGram_off",
  "description": "Text shortcuts, quick command calculations, and currency rates right inside the input field."
}
```

* `id` — Unique identifier (letters, digits, dashes, underscores).
* `name` — Display title in UI.
* `version` — Semantic version (e.g., `1.0.0`).
* `author` — Author name or handle.
* `author_url` — Link opened when tapping the author field (`https://t.me/...` or GitHub).
* `description` — Detailed feature description.

---

## 3. Installation & Distribution

NothingGram provides a seamless installation flow:

### Method 1: Directly from any Telegram Chat (Recommended)
1. Send or receive a `.nplug` file in any chat, channel, or Saved Messages.
2. Tap the file attachment.
3. NothingGram recognizes the plugin and opens the Nothing sheet:
   - Plugin title, version, author link, and description.
   - **"View Files"** button — inspect all files and source code before installing.
   - **"AI Security Audit"** button — run automated safety checks.
   - **"Install Plugin"** button — installs and activates immediately without restarting.

### Method 2: Via NothingGram Settings
1. Go to **Settings -> [ NOTHING ] PLUGINS**.
2. Tap the **"+"** icon in the top right corner.
3. Select any `.nplug` file using the system file picker.

### Method 3: Local Development Folder
For quick local testing on device, place unpacked files into:
`/sdcard/NothingGram/plugins/my_plugin/`

---

## 4. Development: The `nothinggram` Module

All interactions are handled via:
```python
import nothinggram
```

### 4.1. Message Interception: `@nothinggram.on_send`

Called immediately before the user sends a message into the chat.

The `msg` object provides:
* `msg.text` — The message text string. You can modify this in place.
* `msg.chat_id` — Telegram dialog/chat ID.
* `msg.reply_to_id` — Replied message ID (or 0).
* `msg.cancel()` — Cancels sending. The message will not be sent and the input field clears.

```python
import nothinggram

@nothinggram.on_send
def filter_messages(msg):
    text = msg.text.strip()
    
    if text == ".shrug":
        msg.text = r"¯\_(ツ)_/¯"
        
    elif text.startswith(".caps "):
        msg.text = text[6:].upper()
        
    elif text == ".cancel":
        msg.cancel()
        nothinggram.toast("Sending canceled by plugin!")

    return msg
```

---

### 4.2. Custom Commands: `@nothinggram.on_command`

Registers custom slash commands:

```python
import nothinggram

@nothinggram.on_command("reverse")
def cmd_reverse(msg):
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        msg.text = parts[1][::-1]
    return msg

@nothinggram.on_command("calc")
def cmd_calc(msg):
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        try:
            result = eval(parts[1], {"__builtins__": None}, {})
            msg.text = f"🧮 {parts[1]} = {result}"
        except Exception as e:
            msg.text = f"Error: {e}"
    return msg
```

---

### 4.3. Direct API Methods

| Method | Description | Example |
|---|---|---|
| `nothinggram.send(chat_id, text, reply_to_id=0)` | Send new message into chat | `nothinggram.send(msg.chat_id, "Done!")` |
| `nothinggram.edit(chat_id, message_id, new_text)` | Edit existing message | `nothinggram.edit(msg.chat_id, 12345, "Updated")` |
| `nothinggram.delete(chat_id, message_id)` | Delete message | `nothinggram.delete(msg.chat_id, 12345)` |
| `nothinggram.toast(text)` | Show system Android toast | `nothinggram.toast("Ready")` |
| `nothinggram.copy(text)` | Copy string to clipboard | `nothinggram.copy("SECRET_KEY")` |
| `nothinggram.log(text)` | Print to Android logcat with `[NothingPlugin]` | `nothinggram.log("Processing...")` |
| `nothinggram.vibrate(ms=50)` | Trigger haptic feedback | `nothinggram.vibrate(50)` |
| `nothinggram.get_current_user()` | Get dictionary of current logged-in user | `user = nothinggram.get_current_user()` |
| `nothinggram.get_app_context()` | Get Android `ApplicationContext` | `ctx = nothinggram.get_app_context()` |
| `nothinggram.jclass(class_name)` | Import any Java / Telegram class | `cls = nothinggram.jclass(...)` |

---

## 5. Network Requests & Zero Loading Dialogs

Plugins possess **full network access**:
* Python standard libraries (`urllib.request`, `http.client`, `socket`) work out of the box.
* **No Loading Dialogs:** Telegram never shows any loading spinners or progress popups when a plugin accesses the network. Python sockets execute purely in the background.

### Asynchronous Execution: `@nothinggram.async_task`

```python
import nothinggram
import urllib.request
import json

@nothinggram.async_task
def fetch_rates(chat_id):
    try:
        url = "https://api.exchangerate-api.com/v4/latest/USD"
        with urllib.request.urlopen(url, timeout=5) as resp:
            data = json.loads(resp.read().decode())
            nothinggram.send(chat_id, f"💵 EUR: {data['rates']['EUR']}")
    except Exception as e:
        nothinggram.toast(f"Network error: {e}")

@nothinggram.on_command("rates")
def cmd_rates(msg):
    fetch_rates(msg.chat_id)
    msg.cancel()
    return msg
```

---

## 6. App Permissions & Direct Java Interop

Because plugins run inside the NothingGram process, they inherit all permissions:
* Internet access (`INTERNET`, `ACCESS_NETWORK_STATE`)
* Filesystem access
* System vibration & haptics
* Clipboard read/write

### Accessing Java / Telegram internals with `nothinggram.jclass`:

```python
import nothinggram

def get_account_id():
    UserConfig = nothinggram.jclass("org.telegram.messenger.UserConfig")
    current_account = UserConfig.selectedAccount
    user = UserConfig.getInstance(current_account).getCurrentUser()
    return user.id
```

---

## 7. Lifecycle: `on_load` & `on_unload`

```python
import nothinggram

def on_load():
    nothinggram.log("Plugin loaded!")

def on_unload():
    nothinggram.log("Plugin unloaded!")
```

---

## 8. Debugging

View real-time logs via adb:
```bash
adb logcat -s NothingPlugin:V
```


## SDK v0.2.0 Update — Visuals, UI Helpers, Network, Chat, HTTP & Timers

NothingGram v0.2.0 expands the Python SDK (`import nothinggram`) so plugins can control visuals, light/dark themes, MTProto network tuning, chat inspection, HTTP requests, and timers without manual reflection boilerplate.

### Visuals & Liquid Glass (`nothinggram.visuals`)
- `motion_blur` (`bool`), `motion_blur_intensity` (`1..50`), `motion_blur_mode` (`0` Directional, `1` Kinetic+Stretch, `2` Soft)
- `particle_style` (`0` Snow, `1` Sakura, `2` Matrix, `3` Rain, `4` Leaves), `particle_count` (`20..300`), `particle_speed`, `particle_size`
- `liquid_glass` (`bool`), `glass_alpha`, `glass_blur`, `glass_refraction`, `glass_ior`, `glass_preset(0..3)`
- `font_choice` (`0` NType 82, `1` Onest, `2` Geist, `3` System)

### Theme & Quick UI (`nothinggram.theme`, `nothinggram.ui`)
- `theme.is_dark`, `theme.palette()`, `theme.color(token)` (`bg`, `surface`, `card`, `elevated`, `pill`, `text`, `secondary`, `muted`, `accent`, `border`, `divider`, `glass`), `theme.dp(v)`, `theme.sp(v)`, `theme.round_bg(fill, radius_dp, stroke_color, stroke_dp)`.
- `ui.current_chat_id`, `ui.create_card(...)`, `ui.create_text(...)`, `ui.create_button(...)`.

### Technical & Network (`nothinggram.tech`)
- `tech.network_info()`, `tech.set_download(chunk_kb, requests, big_mb)`, `tech.set_upload(chunk_kb, requests, connections, buffer_mb)`, `tech.preset(0..4)`
- `tech.app_version`, `tech.android_sdk`, `tech.is_ghost`, `tech.is_screen_on`, `tech.is_foreground`, `tech.pulse(ms)`

### Chats, HTTP & Timers
- `nothinggram.edit(chat_id, msg_id, new_text)` now executes a real MTProto `messages.editMessage` call.
- `@nothinggram.on_receive` is now actively dispatched for incoming messages (`msg.chat_id`, `msg.message_id`, `msg.text`, `msg.sender_id`, `msg.is_outgoing`).
- `chat.info(chat_id)`, `chat.user(user_id)`, `chat.reply(chat_id, msg_id, text)`, `chat.forward(from_id, to_id, msg_id)`.
- `http.get(url, headers=None, timeout=10)`, `http.post_json(url, data, headers=None, timeout=10)` (run inside `@async_task`).
- `tid = set_interval(fn, ms)` / `clear_interval(tid)` (auto-cleared on plugin unload).
