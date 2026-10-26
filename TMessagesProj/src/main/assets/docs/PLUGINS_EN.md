# NothingGram Plugin Development Documentation (.nplug)

> **Specification Version:** 1.0.0  
> **Package Format:** `.nplug` (ZIP archive)  
> **Runtime Environment:** Python 3 (Chaquopy) + Java/Kotlin Bridge  
> **Official Repository:** [github.com/kaktus-nothing/NothingGram](https://github.com/kaktus-nothing/NothingGram)  
> **Official Channel:** [@NothingGram_off](https://t.me/NothingGram_off)

---

## 1. Introduction

**NothingGram Plugins** is an extensible component framework for NothingGram on Android, enabling developers to build custom features, automated workflows, and UI extensions using Python and Java APIs with full access to Telegram internals and Nothing Phone hardware features (including the Glyph Interface).

### Key Plugin Capabilities
* **Message Interception**: Real-time filtering, pre-send message rewriting, and message blocking.
* **Incoming Events**: React to incoming messages, channel posts, and system events.
* **Custom Commands**: Create dot-commands (e.g., `.ping`, `.ai`, `.sh`, `.calc`).
* **UI Integration**: Add custom items to message bubble context menus, drawer navigation, and chat headers.
* **Programmatic Messaging**: Send, edit, delete messages, and react to chats on behalf of the user.
* **Hardware & Glyph Integration**: Trigger Nothing Phone Glyph LEDs and play native notification sounds.
* **Persistent Settings**: Built-in key-value storage synchronized across app launches.

---

## 2. The `.nplug` Package Specification

An `.nplug` package is a standard **ZIP archive** with the `.nplug` file extension. The archive must contain:

```
my_plugin.nplug
├── metadata.json       (REQUIRED: plugin declaration and metadata)
├── icon.png            (RECOMMENDED: squircle icon)
├── plugin.py           (REQUIRED: main Python script)
├── requirements.txt    (OPTIONAL: pip dependencies)
└── assets/             (OPTIONAL: additional modules, compiled .pyc, sounds, configs)
```

### Supported Icon Formats
The icon file in the root directory can be named:
* `icon.png` (recommended, 512x512 or 256x256 px)
* `icon.jpg` / `icon.jpeg`
* `icon.webp`
* `icon.svg`
* `icon.gif`

NothingGram displays this icon on a custom card, automatically masked to a Nothing-style squircle (semi-rounded square with 14dp corner radius).

---

## 3. The `metadata.json` Manifest

The `metadata.json` file describes the plugin metadata, author details, and permissions.

### Example Manifest:

```json
{
  "id": "glyph_quick_reply",
  "name": "Glyph Quick Reply",
  "version": "1.0.0",
  "author": "@developer_tg",
  "author_url": "https://t.me/developer_tg",
  "description": "Automatic quick replies via dot-commands and Nothing Glyph alerts on incoming messages.",
  "requirements": [],
  "permissions": [
    "messages.read",
    "messages.send",
    "ui"
  ]
}
```

### Field Definitions:

| Field | Type | Required | Description |
|---|---|---|---|
| `id` | `string` | **Yes** | Unique identifier (latin letters, numbers, hyphens, and underscores only). Example: `nothing_tools`. |
| `name` | `string` | **Yes** | Display name shown on the plugin card in Settings. |
| `version` | `string` | **Yes** | Semantic version string (e.g., `1.0.0`, `2.1.4-beta`). |
| `author` | `string` | **Yes** | Author username or handle (e.g., `@NothingGram_off`). |
| `author_url` | `string` | No | Clickable URL (e.g., `https://t.me/...` or Telegram username). Displayed on the card in Nothing Red accent color. |
| `description` | `string` | **Yes** | Concise description of the plugin's functionality (up to 3 lines on card). |
| `requirements` | `array` | No | List of external Python packages (e.g., `["requests"]`). |
| `permissions` | `array` | No | App permissions requested (`messages.read`, `messages.send`, `ui`, `network`, `files`). |

---

## 4. Code Guidelines & Open Source Policy

1. **Open Source Core**: The primary entry point and user-facing logic must be delivered as readable Python source (`plugin.py`).
2. **Bytecode & Binaries**: Developers are permitted to bundle compiled bytecode (`.pyc`) and binary helper assets alongside source files for performance optimization.
3. **AI Code Audit**: NothingGram includes automated static analysis and AI inspection capabilities to evaluate plugin safety before execution.

---

## 5. Python API Reference (`base_plugin.py`)

All plugins in `plugin.py` inherit from `BasePlugin`.

### Base `plugin.py` Template:

```python
from base_plugin import BasePlugin, HookResult, MenuItemType

class MyPlugin(BasePlugin):

    def on_plugin_load(self):
        """Called when the plugin is enabled or upon app startup."""
        self.log("Plugin loaded successfully!")
        self.add_on_send_message_hook()

    def on_plugin_unload(self):
        """Called when the plugin is disabled by the user."""
        self.log("Plugin unloaded")

    def on_send_message_hook(self, account, params):
        """
        Intercept outgoing messages before sending.
        Returns:
          - HookResult.DEFAULT: allow message unchanged
          - HookResult.CANCEL: block sending
          - HookResult(strategy=HookResult.MODIFY, params=params): modify text
        """
        message_text = params.get("message", "")
        
        # Example: .ping command
        if message_text.strip() == ".ping":
            params["message"] = "🏓 **Pong!** NothingGram Glyph Engine v1.0"
            return HookResult(strategy=HookResult.MODIFY, params=params)

        return HookResult.DEFAULT
```

### Plugin Lifecycle:

* `on_plugin_load(self)`: Setup data structures, register hooks and menu items.
* `on_plugin_unload(self)`: Release resources, unregister listeners.
* `on_app_event(self, event_type)`: App events (`AppEvent.START`, `AppEvent.STOP`, `AppEvent.RESUME`, `AppEvent.PAUSE`).

### Sending and Modifying Messages:

```python
# Register the hook
self.add_on_send_message_hook(priority=0)

# Client methods
def send_custom_reply(self, peer_id, text):
    self.client.send_message(peer_id, text)

def edit_existing_message(self, peer_id, message_id, new_text):
    self.client.edit_message(peer_id, message_id, new_text)

def delete_messages(self, peer_id, message_ids):
    self.client.delete_messages(peer_id, message_ids)
```

### Context Menu Integration:

```python
def on_plugin_load(self):
    self.add_menu_item(
        menu_type=MenuItemType.MESSAGE_CONTEXT_MENU,
        text="Ask AI Assistant",
        on_click=self.handle_ai_ask
    )

def handle_ai_ask(self, context):
    selected_text = context.get("text", "")
    self.log(f"User selected: {selected_text}")
    # Process text or show an in-app Bulletin notification
```

### Plugin Settings Storage:

```python
# Read setting with default fallback
api_key = self.get_setting("custom_key", "default_value")

# Persist setting
self.set_setting("custom_key", "sk-1234567890")
```

---

## 6. Practical Examples

### Example 1: In-Chat Calculator (`.calc`)

```python
from base_plugin import BasePlugin, HookResult

class CalcPlugin(BasePlugin):
    def on_plugin_load(self):
        self.log("CalcPlugin loaded")
        self.add_on_send_message_hook()

    def on_send_message_hook(self, account, params):
        text = params.get("message", "").strip()
        if text.startswith(".calc "):
            expr = text[6:].strip()
            try:
                res = eval(expr, {"__builtins__": None}, {})
                params["message"] = f"🔢 **Expression:** `{expr}`\n**Result:** `{res}`"
                return HookResult(strategy=HookResult.MODIFY, params=params)
            except Exception as e:
                params["message"] = f"❌ Calculation Error: `{e}`"
                return HookResult(strategy=HookResult.MODIFY, params=params)

        return HookResult.DEFAULT
```

### Example 2: Auto-Responder for Mentions

```python
from base_plugin import BasePlugin, HookResult

class MentionResponderPlugin(BasePlugin):
    def on_plugin_load(self):
        self.log("MentionResponderPlugin active")

    def on_update_hook(self, update_name, account, update):
        if update_name in ("updateNewChannelMessage", "updateNewMessage"):
            # Inspect update and trigger automated responses
            pass
        return HookResult.DEFAULT
```

---

## 7. Packaging and Installation

### Bundling via Terminal:
Navigate to your plugin directory and archive the files:

```bash
cd /path/to/my_plugin
zip -r my_plugin.nplug metadata.json icon.png plugin.py
```

### Installation Methods:
1. **Via NothingGram Settings**:
   * Open **NothingGram Settings** → **Plugins**
   * Tap **+ Install .nplug** in the top bar or on-screen button
   * Select your `.nplug` archive using the file picker.
2. **Via Local Device Storage**:
   * Copy `.nplug` files into `/sdcard/NothingGram/plugins/`
   * Open the Plugins screen in NothingGram and tap the **Refresh** icon.
3. **Directly from Telegram Chats**:
   * Send an `.nplug` file to Saved Messages or any chat, tap it, and select "Install Plugin".

---

## 8. Community & Developer Support

* **Official Channel:** [@NothingGram_off](https://t.me/NothingGram_off)
* **GitHub Repository:** [github.com/kaktus-nothing/NothingGram](https://github.com/kaktus-nothing/NothingGram)
* For technical inquiries, bug reports, and API contributions, submit an Issue or PR on GitHub!
