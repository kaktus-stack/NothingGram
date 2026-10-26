# NothingGram Plugin SDK 🔴

Official plugin development guide for NothingGram.  
No monstrous classes, no `BasePlugin` inheritance, and zero boilerplate — pure, elegant Python with direct access to Telegram and Android APIs.

---

## 1. Quick Start: Plugin Structure

Every plugin is a standard ZIP archive with the `.nplug` extension.

```
my_plugin.nplug (ZIP archive)
├── metadata.json       # Plugin manifest
├── plugin.py           # Main Python code
└── icon.png            # Plugin icon (square / squircle)
```

---

## 2. Manifest: metadata.json

Each plugin must include `metadata.json` at the root of the archive:

```json
{
  "id": "text_enhancer",
  "name": "Text Enhancer 🔴",
  "version": "1.0.0",
  "author": "@kaktus_nothing",
  "author_url": "https://t.me/NothingGram_off",
  "description": "Automatically expands shortcuts, calculates math, and adds custom slash commands."
}
```

* `id` — Unique plugin identifier (alphanumeric, dashes, underscores).
* `name` — Display name of the plugin.
* `version` — Semantic version (e.g. `1.0.0`).
* `author` — Developer username or name.
* `author_url` — Clickable Telegram link (`https://t.me/...`).
* `description` — Short summary of plugin capabilities.

---

## 3. Writing Code: plugin.py

Simply import the `nothinggram` module!

### Example 1: Intercept & Modify Outgoing Messages

To edit a message before sending (or drop/cancel it):

```python
import nothinggram

@nothinggram.on_send
def modify_outgoing(msg):
    # msg.text - message text
    # msg.chat_id - chat ID
    
    if msg.text == ".shrug":
        msg.text = r"¯\_(ツ)_/¯"
        
    elif msg.text.startswith(".upper "):
        msg.text = msg.text[7:].upper()
        
    elif msg.text == ".secret":
        msg.cancel()  # cancel transmission
        nothinggram.toast("Send canceled by plugin!")

    return msg
```

### Example 2: Custom Slash Commands

Use `@nothinggram.on_command` to handle custom commands:

```python
import nothinggram

@nothinggram.on_command("reverse")
def cmd_reverse(msg):
    # /reverse <text> reverses words
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        msg.text = parts[1][::-1]
    return msg
```

---

## 4. Direct Actions: Telegram API

The `nothinggram` module provides direct actions:

### `nothinggram.send(chat_id, text, reply_to_id=0)`
Sends a new text message.
```python
nothinggram.send(msg.chat_id, "Hello from plugin!")
```

### `nothinggram.edit(chat_id, message_id, new_text)`
Edits an existing sent message.
```python
nothinggram.edit(msg.chat_id, msg.message_id, "Updated text")
```

### `nothinggram.delete(chat_id, message_id)`
Deletes a message from the chat.
```python
nothinggram.delete(msg.chat_id, msg.message_id)
```

### `nothinggram.toast(text)`
Displays an Android toast notification popup.
```python
nothinggram.toast("Plugin activated! 🔴")
```

### `nothinggram.copy(text)`
Copies string to Android system clipboard.
```python
nothinggram.copy("Secret key")
```

### `nothinggram.log(text)`
Outputs text to Android logcat with `[NothingPlugin]` tag.
```python
nothinggram.log("Message processed")
```

---

## 5. Plugin Lifecycle

You can define `on_load()` and `on_unload()` hooks:

```python
import nothinggram

def on_load():
    nothinggram.log("Plugin activated!")

def on_unload():
    nothinggram.log("Plugin deactivated!")
```

---

## 6. Installing Plugins in NothingGram

1. **Directly in Chat:**
   - Tap any `.nplug` file in Telegram chats.
   - NothingGram automatically opens the installation modal with archive file inspector, AI code security audit, and one-tap install.

2. **From Local Storage:**
   - Go to **Settings -> Plugins**.
   - Tap **«+»** at the top right to choose a local file, or place the extracted plugin directory into `/NothingGram/plugins/`.
