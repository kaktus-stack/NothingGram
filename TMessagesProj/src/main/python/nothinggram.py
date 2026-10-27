"""NothingGram Modern Plugin SDK
Pure Python, zero-boilerplate, direct Telegram API bridge.
Provides ART method hooking (Pine / Xposed), declarative Nothing AMOLED settings UI,
embedded DEX execution, MTProto calls, and lifecycle events.
"""

import sys
import os
import json
import traceback
from dataclasses import dataclass
from typing import Any, Callable, List, Optional, Union

# Global Registries
_on_send_handlers = []
_on_receive_handlers = []
_command_handlers = {}
_chat_menu_actions = {}  # title -> callback(chat_id)
_loaded_plugins = {}     # plugin_id -> module_dict
_plugin_settings = {}   # plugin_id -> callable or list of items
_plugin_configs = {}    # plugin_id -> PluginConfig
_plugin_hooks = {}      # plugin_id -> list of unhook_ids
_active_plugin_id = None  # Current plugin being loaded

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
        count = nothinggram.get_chat_message_count(chat_id)
        nothinggram.bulletin(f"Сообщений: {count}")
    """
    def decorator(func):
        _chat_menu_actions[str(title)] = func
        return func
    return decorator


# ==========================================
# ART Method Hooking (Pine / Xposed Engine)
# ==========================================

def _get_hook_bridge():
    try:
        from org.telegram.nothing.plugins import NothingHookBridge
        return NothingHookBridge
    except Exception as e:
        log(f"HookBridge import error: {e}")
        return None

class HookParam:
    """Pythonic wrapper around Pine/Xposed MethodHookParam."""
    def __init__(self, raw_param):
        self._raw = raw_param

    @property
    def this_object(self):
        return self._raw.getThisObject()

    @property
    def thisObject(self):
        return self._raw.getThisObject()

    @property
    def method(self):
        return self._raw.getMethod()

    @property
    def args(self):
        return self._raw.getArgs()

    def get_arg(self, index):
        return self._raw.getArg(int(index))

    def set_arg(self, index, value):
        self._raw.setArg(int(index), value)

    @property
    def result(self):
        return self._raw.getResult()

    def set_result(self, value):
        self._raw.setResult(value)

    @property
    def throwable(self):
        return self._raw.getThrowable()

    def set_throwable(self, throwable):
        self._raw.setThrowable(throwable)

    def has_throwable(self):
        return self._raw.hasThrowable()

    def __repr__(self):
        return f"<HookParam method={self.method} this={self.this_object} args_len={len(self.args) if self.args else 0}>"


def _wrap_hook_callback(cb):
    if cb is None:
        return None
    def wrapper(java_param):
        try:
            return cb(HookParam(java_param))
        except Exception as e:
            log(f"Error in hook callback: {e}")
            traceback.print_exc()
            return None
    return wrapper


def hook_method(target_class_or_member, method_name=None, before=None, after=None, replace=None, priority=50):
    """Hook a Java method using Pine ART engine.
    Usage:
        nothinggram.hook_method(EditTextCaption, "onDraw", before=my_before, after=my_after)
    """
    bridge = _get_hook_bridge()
    if not bridge:
        log("hook_method: NothingHookBridge is not available")
        return None

    plugin_id = _active_plugin_id

    # Resolve target
    if method_name is None:
        # target_class_or_member is already a Member (Method or Constructor)
        unhook_id = bridge.hookMethod(
            plugin_id,
            target_class_or_member,
            _wrap_hook_callback(before),
            _wrap_hook_callback(after),
            _wrap_hook_callback(replace),
            int(priority)
        )
        if unhook_id and plugin_id:
            _plugin_hooks.setdefault(plugin_id, []).append(unhook_id)
        return unhook_id
    else:
        # Class and method name
        clazz = _resolve_class(target_class_or_member)
        if not clazz:
            log(f"hook_method: could not resolve class {target_class_or_member}")
            return None

        ids = bridge.hookAllMethods(
            plugin_id,
            clazz,
            str(method_name),
            _wrap_hook_callback(before),
            _wrap_hook_callback(after),
            _wrap_hook_callback(replace),
            int(priority)
        )
        if ids and plugin_id:
            for uid in ids:
                _plugin_hooks.setdefault(plugin_id, []).append(uid)
        return ids


def hook_all_methods(clazz, method_name, before=None, after=None, replace=None, priority=50):
    """Hook all overloads of a method on a Java class."""
    return hook_method(clazz, method_name=method_name, before=before, after=after, replace=replace, priority=priority)


def hook_all_constructors(clazz, before=None, after=None, priority=50):
    """Hook all declared constructors on a Java class."""
    bridge = _get_hook_bridge()
    if not bridge:
        return []
    c = _resolve_class(clazz)
    if not c:
        return []
    ids = bridge.hookAllConstructors(
        _active_plugin_id,
        c,
        _wrap_hook_callback(before),
        _wrap_hook_callback(after),
        int(priority)
    )
    if ids and _active_plugin_id:
        for uid in ids:
            _plugin_hooks.setdefault(_active_plugin_id, []).append(uid)
    return ids


def unhook(unhook_id):
    """Unhook a single hook by its unhook_id."""
    bridge = _get_hook_bridge()
    return bridge.unhook(str(unhook_id)) if bridge else False


def hook(target_class, method_name, priority=50):
    """Decorator to hook before and/or after a Java method:
    @nothinggram.hook("org.telegram.ui.Components.EditTextCaption", "onDraw")
    def on_draw_hook(param):
        # param.this_object, param.args, param.result
        pass
    """
    def decorator(func):
        hook_method(target_class, method_name, before=func, priority=priority)
        return func
    return decorator


def hook_before(target_class, method_name, priority=50):
    """Decorator to intercept before a Java method executes:
    @nothinggram.hook_before("org.telegram.ui.ChatActivity", "sendTextMessage")
    def before_send(param):
        pass
    """
    def decorator(func):
        hook_method(target_class, method_name, before=func, priority=priority)
        return func
    return decorator


def hook_after(target_class, method_name, priority=50):
    """Decorator to intercept after a Java method executes:
    @nothinggram.hook_after("org.telegram.ui.Components.EditTextCaption", "onDraw")
    def after_draw(param):
        pass
    """
    def decorator(func):
        hook_method(target_class, method_name, after=func, priority=priority)
        return func
    return decorator


def hook_replace(target_class, method_name, priority=50):
    """Decorator to completely replace a Java method's implementation:
    @nothinggram.hook_replace("com.example.Foo", "getSecret")
    def replace_secret(param):
        return "custom_value"
    """
    def decorator(func):
        hook_method(target_class, method_name, replace=func, priority=priority)
        return func
    return decorator


def _resolve_class(clazz_or_name):
    if isinstance(clazz_or_name, str):
        try:
            return jclass(clazz_or_name)
        except Exception:
            try:
                from java.lang import Class
                return Class.forName(clazz_or_name)
            except Exception as e:
                log(f"Failed to find class '{clazz_or_name}': {e}")
                return None
    elif hasattr(clazz_or_name, "getClass"):
        try:
            from java.lang import Class
            if isinstance(clazz_or_name, Class):
                return clazz_or_name
            return clazz_or_name.getClass()
        except Exception:
            return clazz_or_name
    return clazz_or_name


def find_class(class_name):
    """Find and return a Java Class by fully-qualified name."""
    return _resolve_class(class_name)


def find_method(clazz, name, *param_types):
    """Find a specific Java method by name and parameter types."""
    try:
        c = _resolve_class(clazz)
        if not c:
            return None
        return c.getDeclaredMethod(str(name), *param_types)
    except Exception as e:
        log(f"find_method error for {name}: {e}")
        return None


# ==========================================
# Declarative Settings UI & Config Storage
# ==========================================

@dataclass
class Header:
    """NDot 55 uppercase section header with Nothing Red accent."""
    text: str

    def __post_init__(self):
        self.title = self.text


@dataclass
class Switch:
    """AMOLED row with native Telegram switch."""
    key: str
    text: str
    default: bool = False
    subtext: Optional[str] = None
    on_change: Optional[Callable[[bool], None]] = None

    def __post_init__(self):
        self.title = self.text


@dataclass
class Slider:
    """AMOLED row with interactive Nothing Red slider and live value text."""
    key: str
    text: str
    min: float = 0.0
    max: float = 100.0
    step: float = 1.0
    default: float = 50.0
    on_change: Optional[Callable[[float], None]] = None

    def __post_init__(self):
        self.title = self.text


@dataclass
class Selector:
    """AMOLED row with selection badge opening a bottom sheet with options."""
    key: str
    text: str
    items: List[str]
    default: int = 0
    subtext: Optional[str] = None
    on_change: Optional[Callable[[int], None]] = None

    def __post_init__(self):
        self.title = self.text


@dataclass
class Input:
    """AMOLED row with text field opening an edit dialog."""
    key: str
    text: str
    default: str = ""
    subtext: Optional[str] = None
    on_change: Optional[Callable[[str], None]] = None

    def __post_init__(self):
        self.title = self.text

EditText = Input


@dataclass
class Custom:
    """Embeds a custom Android View directly into the settings screen."""
    builder: Optional[Callable[[Any], Any]] = None
    view: Optional[Any] = None

    def __init__(self, builder_or_view=None, **kwargs):
        if callable(builder_or_view):
            self.builder = builder_or_view
            self.view = None
        else:
            self.view = builder_or_view
            self.builder = kwargs.get("builder")


@dataclass
class Divider:
    """Separator line or subtle section text."""
    text: Optional[str] = None


class PluginConfig:
    """Persistent JSON configuration storage for a plugin."""
    def __init__(self, plugin_id, config_path):
        self.plugin_id = plugin_id
        self.config_path = config_path
        self._data = {}
        self.load()

    def load(self):
        if os.path.isfile(self.config_path):
            try:
                with open(self.config_path, "r", encoding="utf-8") as f:
                    self._data = json.load(f)
            except Exception as e:
                log(f"Config load error for {self.plugin_id}: {e}")

    def save(self):
        try:
            os.makedirs(os.path.dirname(self.config_path), exist_ok=True)
            with open(self.config_path, "w", encoding="utf-8") as f:
                json.dump(self._data, f, indent=2, ensure_ascii=False)
        except Exception as e:
            log(f"Config save error for {self.plugin_id}: {e}")

    def get(self, key, default=None):
        return self._data.get(key, default)

    def set(self, key, value):
        self._data[key] = value
        self.save()

    def all(self):
        return dict(self._data)


class _ConfigProxy:
    """Context-aware config accessor: nothinggram.config.get(key, default)."""
    def _current_config(self):
        pid = _active_plugin_id
        if pid and pid in _plugin_configs:
            return _plugin_configs[pid]
        # Fallback to the first loaded plugin
        if _plugin_configs:
            return next(iter(_plugin_configs.values()))
        return None

    def get(self, key, default=None):
        cfg = self._current_config()
        return cfg.get(key, default) if cfg else default

    def set(self, key, value):
        cfg = self._current_config()
        if cfg:
            cfg.set(key, value)

    def all(self):
        cfg = self._current_config()
        return cfg.all() if cfg else {}

config = _ConfigProxy()


def settings(func):
    """Decorator to declare plugin settings items:
    @nothinggram.settings
    def get_settings():
        return [
            nothinggram.Header("ОСНОВНЫЕ"),
            nothinggram.Switch("enabled", "Включить эффект", default=True),
            nothinggram.Slider("speed", "Скорость анимации", min=1, max=10, step=1, default=5),
        ]
    """
    if _active_plugin_id:
        _plugin_settings[_active_plugin_id] = func
    return func


# Settings submodule for clean imports: from nothinggram.settings import Switch, Slider
class _SettingsSubmodule:
    Header = Header
    Switch = Switch
    Slider = Slider
    Selector = Selector
    Input = Input
    EditText = EditText
    Custom = Custom
    Divider = Divider
    config = config

settings_module = _SettingsSubmodule()
sys.modules[__name__ + ".settings"] = settings_module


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
    """Send a new message to a specific chat."""
    bridge = _get_bridge()
    if bridge:
        bridge.sendMessage(int(chat_id), str(text), int(reply_to_id))

def edit(chat_id, message_id, new_text):
    """Edit an existing message."""
    bridge = _get_bridge()
    if bridge:
        bridge.editMessage(int(chat_id), int(message_id), str(new_text))

def delete(chat_id, message_id):
    """Delete a message from chat."""
    bridge = _get_bridge()
    if bridge:
        bridge.deleteMessage(int(chat_id), int(message_id))

def toast(text):
    """Show an Android toast notification popup."""
    bridge = _get_bridge()
    if bridge:
        bridge.showToast(str(text))

def log(text):
    """Print to Android logcat and developer console with [NothingPlugin] tag."""
    bridge = _get_bridge()
    if bridge:
        if _active_plugin_id:
            bridge.log(_active_plugin_id, str(text))
        else:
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
    """Show Telegram's signature floating animated notification pill."""
    bridge = _get_bridge()
    if bridge:
        bridge.showBulletin(str(text), str(subtitle) if subtitle else "")
    else:
        toast(text)

def get_chat_message_count(chat_id):
    """Query Telegram servers and local SQLite cache to get the accurate message count."""
    bridge = _get_bridge()
    if bridge:
        try:
            return int(bridge.getChatMessageCount(int(chat_id)))
        except Exception as e:
            log(f"get_chat_message_count error: {e}")
    return 0

def rpc(query):
    """Send any raw MTProto RPC request synchronously and return the result TLObject."""
    bridge = _get_bridge()
    if bridge:
        return bridge.sendRpcSync(query)
    return None


# ==========================================
# Visuals & Themes API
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
        bridge = _get_bridge()
        if not bridge:
            return
        if isinstance(color, str):
            c_str = color.strip().lstrip('#')
            if len(c_str) == 6:
                color = int('FF' + c_str, 16)
            else:
                color = int(c_str, 16)
        if isinstance(key, str):
            bridge.setThemeColor(str(key), int(color))
        else:
            bridge.setThemeColor(int(key), int(color))

    def get_color(self, key):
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
    """Allows Python plugins to inject custom Android Views into Telegram screens."""
    @property
    def current_activity(self):
        bridge = _get_bridge()
        return bridge.getCurrentActivity() if bridge else None

    @property
    def current_fragment(self):
        bridge = _get_bridge()
        return bridge.getCurrentFragment() if bridge else None

    @property
    def root_view(self):
        bridge = _get_bridge()
        return bridge.getFragmentRootView() if bridge else None

    def add_overlay(self, view, gravity="bottom_center", width=-1, height=-2, margin_left=0, margin_top=0, margin_right=0, margin_bottom=0):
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
        bridge = _get_bridge()
        if bridge and view:
            bridge.removeView(view)

    def replace(self, old_view, new_view):
        bridge = _get_bridge()
        if bridge and old_view and new_view:
            bridge.replaceView(old_view, new_view)

    def show_bottom_sheet(self, title, view):
        bridge = _get_bridge()
        if bridge and view:
            bridge.showCustomBottomSheet(str(title) if title else "", view)

    def show_dialog(self, title, view, positive="OK", negative="Cancel", on_positive=None, on_negative=None):
        bridge = _get_bridge()
        if bridge and view:
            bridge.showCustomDialog(str(title) if title else "", view, positive, negative, on_positive, on_negative)

ui = _UiModule()


# ==========================================
# Core & Android System Helpers
# ==========================================

def jclass(class_name):
    """Import any Java/Android class by its fully qualified name."""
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
    """Returns a dictionary with details of the current logged-in user."""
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
    """Load compiled Java/Kotlin DEX bytecode directly into Android ART.
    source can be bytes, a local file path, or a base64 encoded string.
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
                    log(f"load_dex: invalid source: {source[:30]}")
                    return None
    except Exception as e:
        log(f"load_dex error: {e}")
    return None

def load_dex_bytes(dex_bytes):
    bridge = _get_bridge()
    return bridge.loadDexFromBytes(bytes(dex_bytes)) if bridge else None

def load_dex_file(dex_path):
    bridge = _get_bridge()
    return bridge.loadDexFromFile(str(dex_path)) if bridge else None

def invoke_static(clazz, method_name, *args):
    """Safely invokes a static method on a dynamically loaded Java class via reflection."""
    if clazz is None:
        raise ValueError("Class cannot be None")
    try:
        bridge = _get_bridge()
        if bridge:
            return bridge.invokeStatic(clazz, str(method_name), list(args))
    except Exception as e:
        log(f"invoke_static bridge fallback: {e}")
    for m in clazz.getDeclaredMethods():
        if str(m.getName()) == str(method_name) and len(m.getParameterTypes()) == len(args):
            m.setAccessible(True)
            return m.invoke(None, *args)
    raise NoSuchMethodError(f"Static method {method_name}/{len(args)} not found")

def run_on_ui(func, *args, **kwargs):
    """Execute a callable on the Android Main UI Thread."""
    try:
        bridge = _get_bridge()
        if bridge:
            bridge.runOnUIThread(lambda: func(*args, **kwargs))
        else:
            AndroidUtilities = jclass("org.telegram.messenger.AndroidUtilities")
            AndroidUtilities.runOnUIThread(lambda: func(*args, **kwargs))
    except Exception as e:
        log(f"run_on_ui error: {e}")

def post_delayed(func, delay_ms, *args, **kwargs):
    """Schedule a callable to run on the UI thread after delay_ms milliseconds."""
    try:
        bridge = _get_bridge()
        if bridge:
            bridge.postDelayed(lambda: func(*args, **kwargs), int(delay_ms))
        else:
            AndroidUtilities = jclass("org.telegram.messenger.AndroidUtilities")
            AndroidUtilities.runOnUIThread(lambda: func(*args, **kwargs), int(delay_ms))
    except Exception as e:
        log(f"post_delayed error: {e}")

import threading

def run_async(func, *args, **kwargs):
    """Execute a function in a background daemon thread."""
    t = threading.Thread(target=func, args=args, kwargs=kwargs, daemon=True)
    t.start()
    return t

def async_task(func):
    """Decorator to make a function automatically run asynchronously."""
    def wrapper(*args, **kwargs):
        return run_async(func, *args, **kwargs)
    return wrapper


# ==========================================
# Plugin Lifecycle & Java Bridge Callbacks
# ==========================================

def load_plugin_script(plugin_id, script_path):
    """Loads and executes a plugin's plugin.py in an isolated environment."""
    global _active_plugin_id
    if not os.path.isfile(script_path):
        log(f"Plugin file not found: {script_path}")
        return False

    plugin_dir = os.path.dirname(script_path)
    config_path = os.path.join(plugin_dir, "config.json")
    plugin_config = PluginConfig(plugin_id, config_path)
    _plugin_configs[plugin_id] = plugin_config

    old_active = _active_plugin_id
    _active_plugin_id = plugin_id

    try:
        scope = {
            "__file__": script_path,
            "__name__": f"nothing_plugin_{plugin_id}",
            "nothinggram": sys.modules[__name__],
            "config": plugin_config,
        }

        with open(script_path, "r", encoding="utf-8") as f:
            code = f.read()

        exec(code, scope)

        # Check for top-level hook functions:
        if "on_send" in scope and callable(scope["on_send"]):
            on_send(scope["on_send"])
        if "on_message_send" in scope and callable(scope["on_message_send"]):
            on_send(scope["on_message_send"])
        if "on_receive" in scope and callable(scope["on_receive"]):
            on_receive(scope["on_receive"])
        if "create_settings" in scope and callable(scope["create_settings"]):
            _plugin_settings[plugin_id] = scope["create_settings"]
        if "on_load" in scope and callable(scope["on_load"]):
            scope["on_load"]()

        # Check if an extera BasePlugin instance was created
        for val in list(scope.values()):
            if hasattr(val, "create_settings") and callable(getattr(val, "create_settings")):
                _plugin_settings[plugin_id] = getattr(val, "create_settings")
                break

        _loaded_plugins[plugin_id] = scope
        log(f"Plugin '{plugin_id}' loaded successfully!")
        return True
    except Exception as e:
        log(f"Failed to execute plugin '{plugin_id}': {e}")
        traceback.print_exc()
        return False
    finally:
        _active_plugin_id = old_active


def unload_plugin(plugin_id):
    """Unloads a plugin, cleans up its hooks, and triggers its on_unload callback."""
    # 1. Clean up hooks
    _plugin_hooks.pop(plugin_id, None)

    # 2. Trigger on_unload
    scope = _loaded_plugins.pop(plugin_id, None)
    if scope and "on_unload" in scope and callable(scope["on_unload"]):
        try:
            scope["on_unload"]()
        except Exception as e:
            log(f"Error in on_unload for '{plugin_id}': {e}")

    # 3. Clean up settings and config
    _plugin_settings.pop(plugin_id, None)
    _plugin_configs.pop(plugin_id, None)
    log(f"Plugin '{plugin_id}' unloaded.")


def get_plugin_settings_items(plugin_id):
    """Returns a list of setting items for the given plugin to be rendered by Java."""
    if plugin_id not in _plugin_settings:
        return []
    provider = _plugin_settings[plugin_id]
    try:
        if callable(provider):
            items = provider()
        else:
            items = provider
        return list(items) if items else []
    except Exception as e:
        log(f"get_plugin_settings_items error for '{plugin_id}': {e}")
        traceback.print_exc()
        return []


def has_plugin_settings(plugin_id):
    """Returns True if the plugin has declared custom settings."""
    if plugin_id in _plugin_settings:
        return True
    return False


def get_plugin_config_val(plugin_id, key, default=None):
    if plugin_id in _plugin_configs:
        return _plugin_configs[plugin_id].get(key, default)
    return default


def set_plugin_config_val(plugin_id, key, value):
    if plugin_id in _plugin_configs:
        _plugin_configs[plugin_id].set(key, value)


def _dispatch_send(chat_id, text, reply_to_id):
    msg = Message(chat_id=chat_id, text=text, reply_to_id=reply_to_id, is_outgoing=True)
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


def get_chat_menu_actions():
    return list(_chat_menu_actions.keys())


def _dispatch_chat_action(title, chat_id):
    if title in _chat_menu_actions:
        try:
            _chat_menu_actions[title](chat_id)
        except Exception as e:
            log(f"Error in chat menu action '{title}': {e}")
            traceback.print_exc()


def eval_code(code_str):
    """Executes arbitrary python expression or statement and returns string output for console."""
    import io
    import sys
    import traceback
    out = io.StringIO()
    old_stdout = sys.stdout
    old_stderr = sys.stderr
    sys.stdout = out
    sys.stderr = out
    try:
        try:
            res = eval(code_str, globals())
            if res is not None:
                print(repr(res))
        except SyntaxError:
            exec(code_str, globals())
        return out.getvalue().rstrip()
    except Exception:
        return f"Error:\n{traceback.format_exc()}"
    finally:
        sys.stdout = old_stdout
        sys.stderr = old_stderr
