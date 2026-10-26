import os
import json
import nothinggram

# Файл локального сохранения статистики
STATS_FILE = os.path.expanduser("~/.nothinggram_msg_stats.json")

def load_stats():
    if os.path.exists(STATS_FILE):
        try:
            with open(STATS_FILE, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            return {}
    return {}

def save_stats(stats):
    try:
        with open(STATS_FILE, "w", encoding="utf-8") as f:
            json.dump(stats, f, indent=2)
    except Exception as e:
        nothinggram.log(f"Error saving stats: {e}")

# Загружаем сохраненную статистику
chat_counts = load_stats()

def get_chat_top_id(chat_id):
    """Прямой доступ к Telegram MessagesController: получаем ID последнего сообщения в чате"""
    try:
        MessagesController = nothinggram.jclass("org.telegram.messenger.MessagesController")
        UserConfig = nothinggram.jclass("org.telegram.messenger.UserConfig")
        account = UserConfig.selectedAccount
        controller = MessagesController.getInstance(account)
        dialog = controller.dialogs_dict.get(int(chat_id))
        if dialog:
            return int(dialog.top_message)
    except Exception as e:
        nothinggram.log(f"Dialog query error: {e}")
    return None

@nothinggram.on_send
def on_message_sent(msg):
    # Не инкрементируем счетчик при вызове команд
    text = msg.text.strip()
    if text.startswith("/count") or text.startswith(".count") or text.startswith("/reset_count"):
        return msg

    chat_key = str(msg.chat_id)
    chat_counts[chat_key] = chat_counts.get(chat_key, 0) + 1
    save_stats(chat_counts)
    return msg

@nothinggram.on_command("count")
def cmd_count(msg):
    chat_key = str(msg.chat_id)
    sent_in_chat = chat_counts.get(chat_key, 0)
    total_all_chats = sum(chat_counts.values())
    top_id = get_chat_top_id(msg.chat_id)

    lines = [
        "📊 [ СТАТИСТИКА СООБЩЕНИЙ ]",
        f"• Отправлено вами в этот чат: {sent_in_chat}",
        f"• Всего отправлено вами (все чаты): {total_all_chats}"
    ]

    if top_id is not None and top_id > 0:
        lines.append(f"• ID последнего сообщения в чате: {top_id}")

    # Заменяем сообщение на сформированный отчет
    msg.text = "\n".join(lines)
    return msg

@nothinggram.on_command("reset_count")
def cmd_reset(msg):
    chat_key = str(msg.chat_id)
    chat_counts[chat_key] = 0
    save_stats(chat_counts)
    nothinggram.toast("Счётчик для этого чата сброшен! 🔴")
    nothinggram.vibrate(40)
    # Отменяем отправку технической команды в чат
    msg.cancel()
    return msg

def on_load():
    nothinggram.log("Message Counter loaded successfully!")

def on_unload():
    save_stats(chat_counts)
    nothinggram.log("Message Counter unloaded!")
