import nothinggram

@nothinggram.on_chat_menu("Переключить снег ❄️")
def on_toggle_snow(chat_id):
    is_snow = nothinggram.visuals.snowflakes
    nothinggram.visuals.snowflakes = not is_snow
    status = "активирован ❄️" if not is_snow else "отключен"
    nothinggram.bulletin("Эффект Nothing Visuals", f"Снегопад {status}")

@nothinggram.on_command("snow")
def cmd_snow(msg):
    is_snow = nothinggram.visuals.snowflakes
    nothinggram.visuals.snowflakes = not is_snow
    status = "активирован ❄️" if not is_snow else "отключен"
    nothinggram.bulletin("Эффект Nothing Visuals", f"Снегопад {status}")
    msg.cancel()
    return msg

def on_load():
    nothinggram.log("Visual Snow plugin loaded!")
