import nothinggram

active_overlay = None

@nothinggram.on_chat_menu("Открыть панель UI 🔴")
def on_open_panel(chat_id):
    ctx = nothinggram.get_app_context()
    if not ctx:
        return

    LinearLayout = nothinggram.jclass("android.widget.LinearLayout")
    TextView = nothinggram.jclass("android.widget.TextView")
    Button = nothinggram.jclass("android.widget.Button")

    panel = LinearLayout(ctx)
    panel.setOrientation(LinearLayout.VERTICAL)

    desc = TextView(ctx)
    desc.setText("Кастомный виджет, созданный на Python и встроенный прямо в Telegram!")
    desc.setTextColor(0xFFCCCCCC)
    desc.setTextSize(13)
    panel.addView(desc)

    btn_snow = Button(ctx)
    btn_snow.setText("❄️ Переключить снегопад")
    btn_snow.setOnClickListener(lambda v: toggle_snow())
    panel.addView(btn_snow)

    btn_overlay = Button(ctx)
    btn_overlay.setText("🔴 Включить/выключить баннер")
    btn_overlay.setOnClickListener(lambda v: toggle_overlay())
    panel.addView(btn_overlay)

    nothinggram.ui.show_bottom_sheet("[ NOTHING ] КАСТОМНЫЙ UI", panel)

def toggle_snow():
    nothinggram.visuals.snowflakes = not nothinggram.visuals.snowflakes
    state = "включен ❄️" if nothinggram.visuals.snowflakes else "отключен"
    nothinggram.bulletin(f"Снегопад {state}")

def toggle_overlay():
    global active_overlay
    if active_overlay is not None:
        nothinggram.ui.remove(active_overlay)
        active_overlay = None
        nothinggram.bulletin("Баннер удален")
    else:
        ctx = nothinggram.get_app_context()
        TextView = nothinggram.jclass("android.widget.TextView")
        banner = TextView(ctx)
        banner.setText("🔴 [ NOTHING ] ПЛАГИН АКТИВЕН")
        banner.setTextColor(0xFFFFFFFF)
        banner.setBackgroundColor(0xDD000000)
        banner.setPadding(30, 16, 30, 16)
        nothinggram.ui.add_overlay(banner, gravity="bottom_center", margin_bottom=90)
        active_overlay = banner
        nothinggram.bulletin("Баннер добавлен на экран")
