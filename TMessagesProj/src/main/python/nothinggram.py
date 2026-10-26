"""NothingGram Modern Plugin SDK
Pure Python, zero-boilerplate, direct Telegram API bridge.
No BasePlugin inheritance required.
"""

import sys
import os
import traceback

# Internal registry of active plugin handlers
_on_send_handlers = []
_on_receive_handlers = []
_command_handlers = {}
_loaded_plugins = {}  # plugin_id -> module_dict

class Message:
    """Represents a Telegram message in NothingGram plugin lifecycle."""
    def __init__(self, chat_id=0, text="", message_id=0, reply_to_id=0, is_outgoing=True):
        self.chat_id = chat_id
        self.text = text or ""
        self.message_id = message_id
        self.reply_to_id = reply_to_id
        self.is_outgoing = is_outgoing
        self._cancelled = False

    def cancel(self):
        """Cancel message transmission / drop message."""
        self._cancelled = True

    @property
    def is_cancelled(self):
        return self._cancelled

    def edit(self, new_text):
        """Modify the message text before it is sent."""
        self.text = str(new_text)
        return self

    def __repr__(self):
        return f"<Message chat_id={self.chat_id} text='{self.text}' cancelled={self._cancelled}>"


# ==========================================
# Decorators & Event Registration
# ==========================================

def on_send(func):
    """Decorator to intercept outgoing messages before sending:
    @nothinggram.on_send
    def my_hook(msg):
        msg.text = msg.text + ' 🔴'
        return msg
    """
    if func not in _on_send_handlers:
        _on_send_handlers.append(func)
    return func

def on_receive(func):
    """Decorator to intercept incoming messages:
    @nothinggram.on_receive
    def my_hook(msg):
        print(f'Received: {msg.text}')
        return msg
    """
    if func not in _on_receive_handlers:
        _on_receive_handlers.append(func)
    return func

def on_command(command_name):
    """Decorator to handle slash / dot commands:
    @nothinggram.on_command('shrug')
    def shrug_handler(msg):
        msg.text = r'¯\_(ツ)_/¯'
        return msg
    """
    name = command_name.lstrip('/.').lower()
    def decorator(func):
        _command_handlers[name] = func
        return func
    return decorator


# ==========================================
# Direct Telegram Actions API
# ==========================================

def _get_bridge():
    try:
        from org.telegram.nothing.plugins import NothingBridge
        return NothingBridge
    except Exception as e:
        print(f"[NothingGram Plugin SDK] Bridge import error: {e}")
        return None

def send(chat_id, text, reply_to_id=0):
    """Send a new message to a specific chat:
    nothinggram.send(chat_id, 'Hello from plugin!')
    """
    bridge = _get_bridge()
    if bridge:
        bridge.sendMessage(int(chat_id), str(text), int(reply_to_id))

def edit(chat_id, message_id, new_text):
    """Edit an existing message:
    nothinggram.edit(chat_id, message_id, 'Updated text')
    """
    bridge = _get_bridge()
    if bridge:
        bridge.editMessage(int(chat_id), int(message_id), str(new_text))

def delete(chat_id, message_id):
    """Delete a message from chat:
    nothinggram.delete(chat_id, message_id)
    """
    bridge = _get_bridge()
    if bridge:
        bridge.deleteMessage(int(chat_id), int(message_id))

def toast(text):
    """Show an Android toast notification popup:
    nothinggram.toast('Plugin activated')
    """
    bridge = _get_bridge()
    if bridge:
        bridge.showToast(str(text))

def log(text):
    """Print to Android logcat with [NothingPlugin] tag."""
    bridge = _get_bridge()
    if bridge:
        bridge.log(str(text))
    else:
        print(f"[NothingPlugin] {text}")

def copy(text):
    """Copy text string to Android clipboard."""
    bridge = _get_bridge()
    if bridge:
        bridge.copyToClipboard(str(text))


# ==========================================
# Engine Dispatchers (Invoked by Java Bridge)
# ==========================================

def _dispatch_send(chat_id, text, reply_to_id):
    """Called from Java when a message is about to be sent.
    Returns:
      None -> Cancel sending (drop message)
      str  -> Modified text to send
    """
    msg = Message(chat_id=chat_id, text=text, reply_to_id=reply_to_id, is_outgoing=True)

    # 1. Check command handlers
    stripped = text.strip()
    if stripped.startswith(('/', '.')):
        parts = stripped.split(maxsplit=1)
        cmd_name = parts[0][1:].lower()
        if cmd_name in _command_handlers:
            try:
                res = _command_handlers[cmd_name](msg)
                if res is not None:
                    msg = res
            except Exception as e:
                log(f"Error in command '{cmd_name}': {e}")
                traceback.print_exc()

    if msg.is_cancelled:
        return None

    # 2. Check on_send handlers
    for handler in _on_send_handlers:
        try:
            res = handler(msg)
            if res is not None:
                msg = res
            if msg.is_cancelled:
                return None
        except Exception as e:
            log(f"Error in on_send handler {handler.__name__}: {e}")
            traceback.print_exc()

    return msg.text

def load_plugin_script(plugin_id, script_path):
    """Loads and executes a plugin's plugin.py in an isolated environment."""
    if not os.path.isfile(script_path):
        log(f"Plugin file not found: {script_path}")
        return False

    try:
        scope = {
            "__file__": script_path,
            "__name__": f"nothing_plugin_{plugin_id}",
            "nothinggram": sys.modules[__name__],
        }

        with open(script_path, "r", encoding="utf-8") as f:
            code = f.read()

        exec(code, scope)

        # Automatically check for top-level hook functions:
        if "on_send" in scope and callable(scope["on_send"]):
            on_send(scope["on_send"])
        if "on_message_send" in scope and callable(scope["on_message_send"]):
            on_send(scope["on_message_send"])
        if "on_receive" in scope and callable(scope["on_receive"]):
            on_receive(scope["on_receive"])
        if "on_load" in scope and callable(scope["on_load"]):
            scope["on_load"]()

        _loaded_plugins[plugin_id] = scope
        log(f"Plugin '{plugin_id}' loaded successfully!")
        return True
    except Exception as e:
        log(f"Failed to execute plugin '{plugin_id}': {e}")
        traceback.print_exc()
        return False

def unload_plugin(plugin_id):
    """Unloads a plugin and triggers its on_unload callback if present."""
    scope = _loaded_plugins.pop(plugin_id, None)
    if scope and "on_unload" in scope and callable(scope["on_unload"]):
        try:
            scope["on_unload"]()
        except Exception as e:
            log(f"Error in on_unload for '{plugin_id}': {e}")
    log(f"Plugin '{plugin_id}' unloaded.")
