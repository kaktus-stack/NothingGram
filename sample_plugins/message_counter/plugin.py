import nothinggram

@nothinggram.on_chat_menu("Посчитать сообщения")
def count_messages(chat_id):
    """Вызывается по клику на кнопку в трёх точках любого чата Telegram."""
    count = nothinggram.get_chat_message_count(chat_id)
    formatted = f"{count:,}".replace(",", " ")
    
    nothinggram.alert(
        "[ NOTHING ] СТАТИСТИКА",
        f"💬 Всего сообщений в этом чате: {formatted}\n🆔 ID чата: {chat_id}"
    )

@nothinggram.on_command("count")
def cmd_count(msg):
    """Альтернативный вызов через команду /count."""
    count = nothinggram.get_chat_message_count(msg.chat_id)
    formatted = f"{count:,}".replace(",", " ")
    
    nothinggram.alert(
        "[ NOTHING ] СТАТИСТИКА",
        f"💬 Всего сообщений в этом чате: {formatted}\n🆔 ID чата: {msg.chat_id}"
    )
    msg.cancel()
    return msg

def on_load():
    nothinggram.log("Message counter plugin loaded successfully!")
