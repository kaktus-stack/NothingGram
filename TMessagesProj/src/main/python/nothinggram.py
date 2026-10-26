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
_chat_menu_actions = {}  # title -> callback(chat_id)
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

def on_chat_menu(title):
    """Decorator to register a custom button in the chat's 3-dots menu:
    @nothinggram.on_chat_menu("Количество сообщений")
    def on_btn_click(chat_id):
        nothinggram.show_message_count(chat_id)
    """
    def decorator(func):
        _chat_menu_actions[str(title)] = func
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

def alert(title, message):
    """Show a native Telegram Alert dialog with an OK button."""
    bridge = _get_bridge()
    if bridge:
        bridge.showAlert(str(title), str(message))
    else:
        log(f"[Alert] {title}: {message}")

def bulletin(text, subtitle=None):
    """Show Telegram's signature floating animated notification pill:
    nothinggram.bulletin("Статистика обновлена", "54 321 сообщений")
    """
    bridge = _get_bridge()
    if bridge:
        bridge.showBulletin(str(text), str(subtitle) if subtitle else "")
    else:
        toast(text)

def get_chat_message_count(chat_id):
    """Query Telegram servers and local SQLite cache to get the accurate message count:
    count = nothinggram.get_chat_message_count(chat_id)
    """
    bridge = _get_bridge()
    if bridge:
        try:
            return int(bridge.getChatMessageCount(int(chat_id)))
        except Exception as e:
            log(f"get_chat_message_count error: {e}")
    return 0

def rpc(query):
    """Send any raw MTProto RPC request synchronously and return the result TLObject:
    res = nothinggram.rpc(TLRPC.TL_help_getConfig())
    """
    bridge = _get_bridge()
    if bridge:
        return bridge.sendRpcSync(query)
    return None


# ==========================================
# Visuals & Themes API (nothinggram.visuals / nothinggram.theme)
# ==========================================

class _VisualsModule:
    """Controls NothingGram visual effects, snowfall, UI corner radii and sticker sizing."""
    @property
    def snowflakes(self):
        bridge = _get_bridge()
        return bridge.isVisualSnowflakesEnabled() if bridge else False

    @snowflakes.setter
    def snowflakes(self, value):
        bridge = _get_bridge()
        if bridge:
            bridge.setVisualSnowflakes(bool(value))

    def set_snowflakes(self, enabled: bool):
        self.snowflakes = enabled

    def is_snowflakes_enabled(self):
        return self.snowflakes

    @property
    def corner_radius(self):
        bridge = _get_bridge()
        return bridge.getVisualCornerRadius() if bridge else 14

    @corner_radius.setter
    def corner_radius(self, radius_dp: int):
        bridge = _get_bridge()
        if bridge:
            bridge.setVisualCornerRadius(int(radius_dp))

    def set_corner_radius(self, radius_dp: int):
        self.corner_radius = radius_dp

    def get_corner_radius(self):
        return self.corner_radius

    @property
    def sticker_size(self):
        bridge = _get_bridge()
        return bridge.getVisualStickerSize() if bridge else 1.0

    @sticker_size.setter
    def sticker_size(self, scale: float):
        bridge = _get_bridge()
        if bridge:
            bridge.setVisualStickerSize(float(scale))

    def set_sticker_size(self, scale: float):
        self.sticker_size = scale

    def get_sticker_size(self):
        return self.sticker_size

visuals = _VisualsModule()


class _ThemeModule:
    """Dynamic Telegram theme and visual manipulation from Python plugins."""
    def set_color(self, key, color):
        """Set a Telegram theme color dynamically:
        nothinggram.theme.set_color("chat_outBubble", "#D71921")
        nothinggram.theme.set_color("actionBarDefault", 0xFF000000)
        """
        bridge = _get_bridge()
        if not bridge:
            return

        # Parse color if hex string
        if isinstance(color, str):
            c_str = color.strip().lstrip('#')
            if len(c_str) == 6:
                color = int('FF' + c_str, 16)
            elif len(c_str) == 8:
                color = int(c_str, 16)
            else:
                color = int(c_str, 16)

        if isinstance(key, str):
            bridge.setThemeColor(str(key), int(color))
        else:
            bridge.setThemeColor(int(key), int(color))

    def get_color(self, key):
        """Get the current color value for a theme key."""
        bridge = _get_bridge()
        if not bridge:
            return 0
        if isinstance(key, str):
            return int(bridge.getThemeColor(str(key)))
        else:
            Theme = jclass("org.telegram.ui.ActionBar.Theme")
            return int(Theme.getColor(int(key)))

theme = _ThemeModule()


# ==========================================
# UI Injection & Custom Views API (nothinggram.ui)
# ==========================================

class _UiModule:
    """Allows Python plugins to inject custom Android Views into Telegram screens,
    replace stock components with custom widgets, or show custom BottomSheets/Dialogs."""

    @property
    def current_activity(self):
        """Active LaunchActivity instance."""
        bridge = _get_bridge()
        return bridge.getCurrentActivity() if bridge else None

    @property
    def current_fragment(self):
        """Active BaseFragment (e.g. ChatActivity, DialogsActivity)."""
        bridge = _get_bridge()
        return bridge.getCurrentFragment() if bridge else None

    @property
    def root_view(self):
        """Root View of the active screen."""
        bridge = _get_bridge()
        return bridge.getFragmentRootView() if bridge else None

    def add_overlay(self, view, gravity="bottom_center", width=-1, height=-2, margin_left=0, margin_top=0, margin_right=0, margin_bottom=0):
        """Inject any custom Android View over the current Telegram screen.
        gravity: 'top_left', 'top_center', 'top_right', 'bottom_left', 'bottom_center', 'bottom_right', 'center'
        width/height: -1 (MATCH_PARENT), -2 (WRAP_CONTENT) or dp value
        """
        bridge = _get_bridge()
        if not bridge or not view:
            return

        Gravity = jclass("android.view.Gravity")
        g_map = {
            "top_left": Gravity.TOP | Gravity.LEFT,
            "top_center": Gravity.TOP | Gravity.CENTER_HORIZONTAL,
            "top_right": Gravity.TOP | Gravity.RIGHT,
            "bottom_left": Gravity.BOTTOM | Gravity.LEFT,
            "bottom_center": Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
            "bottom_right": Gravity.BOTTOM | Gravity.RIGHT,
            "center": Gravity.CENTER
        }
        g_val = g_map.get(str(gravity).lower(), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)
        bridge.addOverlayView(view, g_val, int(width), int(height), int(margin_left), int(margin_top), int(margin_right), int(margin_bottom))

    def remove(self, view):
        """Remove a view from its parent container."""
        bridge = _get_bridge()
        if bridge and view:
            bridge.removeView(view)

    def replace(self, old_view, new_view):
        """Completely replace any existing Telegram View with a custom View."""
        bridge = _get_bridge()
        if bridge and old_view and new_view:
            bridge.replaceView(old_view, new_view)

    def show_bottom_sheet(self, title, view):
        """Show a Nothing AMOLED bottom sheet containing your custom View."""
        bridge = _get_bridge()
        if bridge and view:
            bridge.showCustomBottomSheet(str(title) if title else "", view)

    def show_dialog(self, title, view, positive="OK", negative="Cancel", on_positive=None, on_negative=None):
        """Show an alert dialog containing your custom View."""
        bridge = _get_bridge()
        if bridge and view:
            bridge.showCustomDialog(str(title) if title else "", view, positive, negative, on_positive, on_negative)

ui = _UiModule()


def set_snowflakes(enabled: bool):
    """Enable or disable snowflake background effect in chats."""
    visuals.set_snowflakes(enabled)

def set_corner_radius(radius_dp: int):
    """Set the global UI corner radius in dip (0 to 28)."""
    visuals.set_corner_radius(radius_dp)

def set_sticker_size(scale: float):
    """Set the sticker size multiplier in chats (0.5 to 2.0)."""
    visuals.set_sticker_size(scale)

def set_theme_color(key, color):
    """Dynamically change a Telegram theme color live."""
    theme.set_color(key, color)


# ==========================================
# High-Level Entity Models (Chat, User)
# ==========================================

class Chat:
    """Represents a Telegram dialog (channel, supergroup, group, or private chat)."""
    def __init__(self, chat_id, title="", is_channel=False, is_group=False, messages_count=0, members_count=0):
        self.id = chat_id
        self.title = title
        self.is_channel = is_channel
        self.is_group = is_group
        self._messages_count = messages_count
        self.members_count = members_count

    @property
    def messages_count(self):
        if self._messages_count <= 0:
            self._messages_count = get_chat_message_count(self.id)
        return self._messages_count

    @messages_count.setter
    def messages_count(self, value):
        self._messages_count = int(value)

    def send(self, text):
        return send(self.id, text)

    def count_messages(self):
        self._messages_count = get_chat_message_count(self.id)
        return self._messages_count

    def __repr__(self):
        return f"<Chat id={self.id} title='{self.title}' msgs={self._messages_count}>"

class User:
    """Represents a Telegram user or bot."""
    def __init__(self, user_id, first_name="", last_name="", username="", phone="", is_bot=False):
        self.id = user_id
        self.first_name = first_name
        self.last_name = last_name
        self.username = username
        self.phone = phone
        self.is_bot = is_bot

    @property
    def full_name(self):
        return f"{self.first_name} {self.last_name}".strip()

    def send(self, text):
        return send(self.id, text)

    def __repr__(self):
        return f"<User id={self.id} name='{self.full_name}' username='{self.username}'>"

def get_chat(chat_id):
    """Returns a rich Chat object with details and helper actions:
    chat = nothinggram.get_chat(chat_id)
    """
    try:
        MessagesController = jclass("org.telegram.messenger.MessagesController")
        UserConfig = jclass("org.telegram.messenger.UserConfig")
        account = UserConfig.selectedAccount
        controller = MessagesController.getInstance(account)

        cid = int(chat_id)
        chat = None
        user = None
        if cid < 0:
            chat = controller.getChat(int(abs(cid)))
        else:
            user = controller.getUser(cid)

        if chat:
            title = str(chat.title) if chat.title else f"Chat {chat_id}"
            is_channel = bool(chat.broadcast)
            is_group = bool(chat.megagroup or not chat.broadcast)
            participants = int(chat.participants_count) if hasattr(chat, "participants_count") else 0
        elif user:
            first = str(user.first_name) if user.first_name else ""
            last = str(user.last_name) if user.last_name else ""
            full = f"{first} {last}".strip()
            title = full or (str(user.username) if user.username else f"User {chat_id}")
            is_channel = False
            is_group = False
            participants = 2
        else:
            title = f"Chat {chat_id}"
            is_channel = False
            is_group = False
            participants = 0

        return Chat(chat_id=chat_id, title=title, is_channel=is_channel, is_group=is_group,
                    messages_count=0, members_count=participants)
    except Exception as e:
        log(f"get_chat error: {e}")
        return Chat(chat_id=chat_id, title=f"Chat {chat_id}")

def get_user(user_id):
    """Returns a rich User object with user profile information."""
    try:
        MessagesController = jclass("org.telegram.messenger.MessagesController")
        UserConfig = jclass("org.telegram.messenger.UserConfig")
        account = UserConfig.selectedAccount
        controller = MessagesController.getInstance(account)
        u = controller.getUser(int(user_id))
        if u:
            return User(
                user_id=int(u.id),
                first_name=str(u.first_name or ""),
                last_name=str(u.last_name or ""),
                username=str(u.username or ""),
                phone=str(u.phone or ""),
                is_bot=bool(u.bot)
            )
    except Exception as e:
        log(f"get_user error: {e}")
    return User(user_id=user_id)


# ==========================================
# Direct Core Engine Access
# ==========================================

class _CoreAccess:
    """Direct access to all Telegram Android subsystem singletons without imports."""
    @property
    def account(self):
        return jclass("org.telegram.messenger.UserConfig").selectedAccount

    @property
    def messages_controller(self):
        return jclass("org.telegram.messenger.MessagesController").getInstance(self.account)

    @property
    def messages_storage(self):
        return jclass("org.telegram.messenger.MessagesStorage").getInstance(self.account)

    @property
    def connections_manager(self):
        return jclass("org.telegram.tgnet.ConnectionsManager").getInstance(self.account)

    @property
    def account_instance(self):
        return jclass("org.telegram.messenger.AccountInstance").getInstance(self.account)

core = _CoreAccess()


# ==========================================
# Direct Java & Android System Access
# ==========================================

def jclass(class_name):
    """Import any Java/Android class by its fully qualified name:
    MessagesController = nothinggram.jclass("org.telegram.messenger.MessagesController")
    """
    from java import jclass as _jc
    return _jc(class_name)

def get_app_context():
    """Returns the Android Application Context of NothingGram."""
    try:
        ApplicationLoader = jclass("org.telegram.messenger.ApplicationLoader")
        return ApplicationLoader.applicationContext
    except Exception as e:
        log(f"get_app_context error: {e}")
        return None

def get_current_user():
    """Returns a dictionary with details of the current logged-in user:
    {'id': ..., 'first_name': ..., 'last_name': ..., 'username': ..., 'phone': ...}
    """
    try:
        UserConfig = jclass("org.telegram.messenger.UserConfig")
        user = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser()
        if user:
            return {
                "id": int(user.id),
                "first_name": str(user.first_name or ""),
                "last_name": str(user.last_name or ""),
                "username": str(user.username or ""),
                "phone": str(user.phone or "")
            }
    except Exception as e:
        log(f"get_current_user error: {e}")
    return None

def vibrate(duration_ms=50):
    """Trigger device haptic feedback / vibration."""
    try:
        ctx = get_app_context()
        if ctx:
            vibrator = ctx.getSystemService(ctx.VIBRATOR_SERVICE)
            if vibrator and vibrator.hasVibrator():
                vibrator.vibrate(int(duration_ms))
    except Exception as e:
        log(f"vibrate error: {e}")

def load_dex(source):
    """Load compiled Java/Kotlin DEX or JAR bytecode directly into Android ART.
    source can be:
      - bytes / bytearray: raw DEX bytecode (e.g. base64 decoded or embedded in Python)
      - str: path to a local .dex/.jar file, or a base64 encoded string containing DEX bytecode.
    Returns:
      dalvik.system.DexClassLoader or dalvik.system.InMemoryDexClassLoader instance.

    Example:
      # Загрузка байткода из файла:
      dex = nothinggram.load_dex("/sdcard/Download/my_plugin.dex")
      Worker = dex.loadClass("com.example.FastWorker")
      instance = Worker.newInstance()
      instance.process()
    """
    bridge = _get_bridge()
    if not bridge:
        return None
    try:
        if isinstance(source, (bytes, bytearray)):
            return bridge.loadDexFromBytes(bytes(source))
        elif isinstance(source, str):
            if os.path.isfile(source):
                return bridge.loadDexFromFile(source)
            else:
                try:
                    import base64
                    data = base64.b64decode(source)
                    return bridge.loadDexFromBytes(data)
                except Exception:
                    log(f"load_dex: file not found and string is not base64: {source[:30]}")
                    return None
    except Exception as e:
        log(f"load_dex error: {e}")
    return None

def load_dex_bytes(dex_bytes):
    """Load DEX bytecode directly from in-memory byte array."""
    bridge = _get_bridge()
    return bridge.loadDexFromBytes(bytes(dex_bytes)) if bridge else None

def load_dex_file(dex_path):
    """Load DEX or JAR bytecode from a local filesystem path."""
    bridge = _get_bridge()
    return bridge.loadDexFromFile(str(dex_path)) if bridge else None

def run_on_ui(func, *args, **kwargs):
    """Dispatch a Python callable to execute safely on the Android Main UI Thread."""
    try:
        bridge = _get_bridge()
        if bridge and bridge.getCurrentActivity():
            bridge.getCurrentActivity().runOnUiThread(lambda: func(*args, **kwargs))
    except Exception as e:
        log(f"run_on_ui error: {e}")


# ==========================================
# Background & Network Utilities
# ==========================================

import threading

def run_async(func, *args, **kwargs):
    """Execute a function in a background thread so network calls and heavy tasks
    never freeze the Telegram UI and never trigger ANRs.
    Usage:
        def fetch():
            res = requests.get('https://api.github.com')
            nothinggram.toast(f'Status: {res.status_code}')
        nothinggram.run_async(fetch)
    """
    t = threading.Thread(target=func, args=args, kwargs=kwargs, daemon=True)
    t.start()
    return t

def async_task(func):
    """Decorator to make a function automatically run in a background daemon thread:
    @nothinggram.async_task
    def background_sync():
        requests.post('https://...', json={...})
    """
    def wrapper(*args, **kwargs):
        return run_async(func, *args, **kwargs)
    return wrapper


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


def get_chat_menu_actions():
    """Returns a list of titles for actions registered with @nothinggram.on_chat_menu."""
    return list(_chat_menu_actions.keys())


def _dispatch_chat_action(title, chat_id):
    """Invoked when user taps a custom plugin action in the chat 3-dots menu."""
    if title in _chat_menu_actions:
        try:
            _chat_menu_actions[title](chat_id)
        except Exception as e:
            log(f"Error in chat menu action '{title}': {e}")
            traceback.print_exc()
