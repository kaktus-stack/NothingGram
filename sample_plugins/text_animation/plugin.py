"""Text Animation Plugin for NothingGram
Powered by Pine ART Method Hooks and compiled 120 FPS Dalvik bytecode.
Smooth text entrance, animated typing effects, particles, and sleek Nothing OS settings.
"""

import os
import json
import nothinggram
from nothinggram.settings import Header, Switch, Slider, Selector, Custom, Divider

# Default configuration
DEFAULT_CONFIG = {
    "enabled": True,
    "duration": "300",
    "blur_enabled": True,
    "blur_duration": "300",
    "blur_radius": "10",
    "blur_text_delay": "20",
    "slide_enabled": True,
    "slide_dist": "20",
    "scale_enabled": False,
    "scale_start": "0.0",
    "rotate_enabled": False,
    "rotate_angle": "-15",
    "delete_anim_enabled": True,
    "particle_style": 0,
    "particle_count": "5",
    "particle_speed": "50",
    "particle_spread": "50",
    "particle_size": "50",
    "cursor_enabled": True,
    "cursor_speed": "25",
    "cursor_width": "5",
    "liquid_cursor_enabled": False,
}

_core_class = None
_dex_loaded = False


def _invoke_core(method_name: str, *args):
    """Safely invokes a static method on com.textanimation.TextAnimationCore via reflection."""
    global _core_class
    if _core_class is None:
        raise RuntimeError("TextAnimationCore is not loaded")
    return nothinggram.invoke_static(_core_class, method_name, *args)


def _get_current_settings_dict():
    """Builds full settings dictionary merging defaults with config.json."""
    res = dict(DEFAULT_CONFIG)
    for k in DEFAULT_CONFIG:
        val = nothinggram.config.get(k, DEFAULT_CONFIG[k])
        res[k] = val
    return res


def _sync_to_core():
    """Sends current settings to the compiled DEX engine."""
    global _core_class, _dex_loaded
    if not _core_class or not _dex_loaded:
        return
    try:
        settings_dict = _get_current_settings_dict()
        settings_json = json.dumps(settings_dict, ensure_ascii=False)
        _invoke_core("updateSettings", settings_json)
        nothinggram.log("TextAnimation settings synchronized to core.")
    except Exception as e:
        nothinggram.log(f"Error syncing settings to TextAnimationCore: {e}")


def on_load():
    """Plugin entry point: load DEX and initialize ART method hooks."""
    global _core_class, _dex_loaded
    nothinggram.log("Initializing Text Animation plugin...")

    dex_path = os.path.join(os.path.dirname(__file__), "text_animation.dex")
    if not os.path.isfile(dex_path):
        nothinggram.log(f"DEX bytecode not found at: {dex_path}")
        return

    try:
        dex_loader = nothinggram.load_dex_file(dex_path)
        if not dex_loader:
            nothinggram.log("Failed to load DEX file into ART.")
            return

        _core_class = dex_loader.loadClass("com.textanimation.TextAnimationCore")
        _invoke_core("start")
        _dex_loaded = True
        nothinggram.log("TextAnimationCore started and ART hooks installed successfully!")

        # Sync initial settings
        nothinggram.post_delayed(_sync_to_core, 150)
    except Exception as e:
        nothinggram.log(f"Failed to start TextAnimationCore: {e}")
        import traceback
        traceback.print_exc()


def on_unload():
    """Unload callback: remove all ART hooks and clean up memory."""
    global _core_class, _dex_loaded
    if _core_class and _dex_loaded:
        try:
            _invoke_core("unload")
            nothinggram.log("TextAnimationCore unloaded.")
        except Exception as e:
            nothinggram.log(f"Error unloading TextAnimationCore: {e}")
    _dex_loaded = False
    _core_class = None


def _on_param_change(_val):
    _sync_to_core()


# ==========================================
# Live Typing Preview Widget for Settings
# ==========================================

def create_preview_view(context):
    """Creates a real-time animated text preview field inside the settings screen."""
    try:
        LinearLayout = nothinggram.jclass("android.widget.LinearLayout")
        TextView = nothinggram.jclass("android.widget.TextView")
        EditTextBoldCursor = nothinggram.jclass("org.telegram.ui.Components.EditTextBoldCursor")
        TypedValue = nothinggram.jclass("android.util.TypedValue")
        AndroidUtilities = nothinggram.jclass("org.telegram.messenger.AndroidUtilities")
        LayoutHelper = nothinggram.jclass("org.telegram.ui.Components.LayoutHelper")

        container = LinearLayout(context)
        container.setOrientation(LinearLayout.VERTICAL)
        container.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(16))

        title = TextView(context)
        title.setText("ЖИВОЙ ПРЕДПРОСМОТР ВВОДА")
        title.setTextColor(0xFFD71921)
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11)
        try:
            NothingTheme = nothinggram.jclass("org.telegram.nothing.ui.NothingTheme")
            title.setTypeface(NothingTheme.getNdotFont())
        except Exception:
            pass
        container.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8))

        # Use EditTextBoldCursor so TextAnimationCore Pine ART hooks process it
        edit = EditTextBoldCursor(context)
        edit.setText("")
        edit.setTextColor(0xFFFFFFFF)
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
        edit.setBackgroundColor(0x00000000)
        edit.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4))
        container.addView(edit, LayoutHelper.createLinear(-1, -2))

        # Animated typing simulation loop
        sample_phrases = [
            "NothingGram — pure aesthetics.",
            "Smooth text entrance at 120 FPS.",
            "Pine ART method hooks in action.",
            "AMOLED Black & NDot typography."
        ]

        state = {"phrase_idx": 0, "char_idx": 0, "deleting": False, "running": True}

        def typing_step():
            if not state["running"]:
                return
            try:
                curr_phrase = sample_phrases[state["phrase_idx"]]
                if not state["deleting"]:
                    if state["char_idx"] < len(curr_phrase):
                        char_to_add = curr_phrase[state["char_idx"]]
                        state["char_idx"] += 1
                        edit.append(char_to_add)
                        nothinggram.post_delayed(typing_step, 75)
                    else:
                        state["deleting"] = True
                        nothinggram.post_delayed(typing_step, 1800)
                else:
                    editable = edit.getText()
                    cur_len = editable.length() if editable is not None else 0
                    if cur_len > 0:
                        editable.delete(cur_len - 1, cur_len)
                        state["char_idx"] = max(0, state["char_idx"] - 1)
                        nothinggram.post_delayed(typing_step, 35)
                    else:
                        state["deleting"] = False
                        state["char_idx"] = 0
                        state["phrase_idx"] = (state["phrase_idx"] + 1) % len(sample_phrases)
                        nothinggram.post_delayed(typing_step, 500)
            except Exception as e:
                nothinggram.log(f"typing_step error: {e}")

        # Start simulation loop after initial render
        nothinggram.post_delayed(typing_step, 300)

        return container
    except Exception as e:
        nothinggram.log(f"create_preview_view error: {e}")
        return None


# ==========================================
# Declarative Settings Definition
# ==========================================

def create_settings():
    """Declares the Nothing OS Settings UI for Text Animation."""
    return [
        Header("ОСНОВНЫЕ ПАРАМЕТРЫ"),
        Switch(
            key="enabled",
            text="Анимация появления текста",
            subtext="Плавное появление каждого символа при вводе",
            default=True,
            on_change=_on_param_change
        ),
        Slider(
            key="duration",
            text="Длительность анимации (мс)",
            min=100.0,
            max=800.0,
            step=25.0,
            default=300.0,
            on_change=_on_param_change
        ),
        Switch(
            key="blur_enabled",
            text="Эффект размытия (Blur)",
            subtext="Размытие символов в момент их проявления",
            default=True,
            on_change=_on_param_change
        ),
        Slider(
            key="blur_radius",
            text="Радиус размытия (px)",
            min=2.0,
            max=30.0,
            step=1.0,
            default=10.0,
            on_change=_on_param_change
        ),
        Switch(
            key="delete_anim_enabled",
            text="Анимация удаления букв",
            subtext="Плавное исчезновение символов при нажатии Backspace",
            default=True,
            on_change=_on_param_change
        ),
        Header("ЧАСТИЦЫ И КУРСОР"),
        Slider(
            key="particle_count",
            text="Количество частиц при вводе",
            min=0.0,
            max=20.0,
            step=1.0,
            default=5.0,
            on_change=_on_param_change
        ),
        Slider(
            key="particle_speed",
            text="Скорость разлёта частиц",
            min=10.0,
            max=100.0,
            step=5.0,
            default=50.0,
            on_change=_on_param_change
        ),
        Switch(
            key="cursor_enabled",
            text="Плавный скользящий курсор",
            subtext="Аппаратно-ускоренная интерполяция позиции каретки",
            default=True,
            on_change=_on_param_change
        ),
        Slider(
            key="cursor_speed",
            text="Скорость перемещения курсора",
            min=10.0,
            max=50.0,
            step=5.0,
            default=25.0,
            on_change=_on_param_change
        ),
        Header("ПРЕДПРОСМОТР"),
        Custom(create_preview_view),
    ]
