import nothinggram

@nothinggram.on_chat_menu("Посчитать сообщения")
def show_chat_count(chat_id):
    """Вызывается по клику на кнопку в трёх точках любого чата Telegram."""
    chat = nothinggram.get_chat(chat_id)
    count = chat.count_messages()
    formatted = f"{count:,}".replace(",", " ")
    
    nothinggram.alert(
        "[ NOTHING ] СТАТИСТИКА",
        f"💬 Чат: {chat.title}\n"
        f"📊 Всего сообщений: {formatted}\n"
        f"🆔 ID чата: {chat.id}"
    )

@nothinggram.on_command("count")
def cmd_count(msg):
    """Вызов через команду /count."""
    msg.cancel()

    def do_count():
        chat = nothinggram.get_chat(msg.chat_id)
        count = chat.count_messages()
        formatted = f"{count:,}".replace(",", " ")
        nothinggram.alert(
            "[ NOTHING ] СТАТИСТИКА",
            f"💬 Чат: {chat.title}\n"
            f"📊 Всего сообщений: {formatted}\n"
            f"🆔 ID чата: {msg.chat_id}"
        )

    nothinggram.run_async(do_count)
    return msg

def on_load():
    nothinggram.log("Message counter loaded successfully!")
