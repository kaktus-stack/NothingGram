# NothingGram Plugin SDK 🔴

Официальная документация по разработке плагинов для NothingGram.  
Никаких классов-монстров, никакой `BasePlugin` и громоздкого бойлерплейта — чистый, лаконичный Python с прямым доступом к API Telegram и операционной системы.

---

## 1. Быстрый старт: Анатомия плагина

Плагин представляет собой обычный ZIP-архив с расширением `.nplug`.

```
my_plugin.nplug (ZIP архив)
├── metadata.json       # Манифест плагина
├── plugin.py           # Основной исполняемый код на Python
└── icon.png            # Иконка плагина в списке (квадратная / полукруглая)
```

---

## 2. Манифест: metadata.json

Каждый плагин обязан содержать файл `metadata.json` в корне архива:

```json
{
  "id": "text_enhancer",
  "name": "Text Enhancer 🔴",
  "version": "1.0.0",
  "author": "@kaktus_nothing",
  "author_url": "https://t.me/NothingGram_off",
  "description": "Автоматически заменяет смайлики и добавляет быстрые команды."
}
```

* `id` — уникальный идентификатор плагина (латиница, цифры, дефис, подчеркивание).
* `name` — отображаемое название плагина.
* `version` — версия по SemVer (например, `1.0.0`).
* `author` — автор плагина (юзернейм или имя).
* `author_url` — кликабельная ссылка на профиль или канал автора (`https://t.me/...`).
* `description` — краткое описание возможностей плагина.

---

## 3. Написание логики: plugin.py

Всё, что вам нужно — это импортировать модуль `nothinggram`!

### Пример 1: Перехват и модификация отправляемых сообщений

Если нужно изменить текст сообщения прямо перед отправкой (или отменить отправку):

```python
import nothinggram

@nothinggram.on_send
def modify_outgoing(msg):
    # msg.text - текст сообщения
    # msg.chat_id - ID чата
    
    # Замена шорткатов на эмодзи
    if msg.text == ".shrug":
        msg.text = r"¯\_(ツ)_/¯"
        
    elif msg.text.startswith(".upper "):
        # Превратить текст в верхний регистр
        msg.text = msg.text[7:].upper()
        
    elif msg.text == ".secret":
        # Отменить отправку сообщения
        msg.cancel()
        nothinggram.toast("Отправка отменена плагином!")

    return msg
```

### Пример 2: Создание кастомных команд

Декоратор `@nothinggram.on_command` позволяет регистрировать команды:

```python
import nothinggram

@nothinggram.on_command("reverse")
def cmd_reverse(msg):
    # Команда /reverse <текст> переворачивает слова
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        msg.text = parts[1][::-1]
    return msg

@nothinggram.on_command("calc")
def cmd_calc(msg):
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        try:
            res = eval(parts[1], {"__builtins__": None}, {})
            msg.text = f"{parts[1]} = {res}"
        except Exception:
            msg.text = "Ошибка вычисления"
    return msg
```

---

## 4. Прямые действия: Telegram API

Модуль `nothinggram` предоставляет функции для управления клиентом:

### `nothinggram.send(chat_id, text, reply_to_id=0)`
Отправляет новое текстовое сообщение в указанный чат.
```python
nothinggram.send(msg.chat_id, "Привет из плагина!")
```

### `nothinggram.edit(chat_id, message_id, new_text)`
Редактирует отправленное сообщение.
```python
nothinggram.edit(msg.chat_id, msg.message_id, "Отредактированный текст")
```

### `nothinggram.delete(chat_id, message_id)`
Удаляет сообщение из чата.
```python
nothinggram.delete(msg.chat_id, msg.message_id)
```

### `nothinggram.toast(text)`
Показывает системное всплывающее уведомление (Android Toast).
```python
nothinggram.toast("Плагин загружен! 🔴")
```

### `nothinggram.copy(text)`
Копирует переданный текст в буфер обмена Android.
```python
nothinggram.copy("Секретный ключ")
```

### `nothinggram.log(text)`
Пишет строку в системный лог Android (`logcat`) с тегом `[NothingPlugin]`.
```python
nothinggram.log("Message processed")
```

---

## 5. События жизненного цикла плагина

Вы можете объявить функции `on_load()` и `on_unload()`:

```python
import nothinggram

def on_load():
    nothinggram.log("Плагин активирован!")

def on_unload():
    nothinggram.log("Плагин отключен!")
```

---

## 6. Установка плагина в NothingGram

1. **Из любого чата Telegram:**
   - Просто отправьте файл с расширением `.nplug` в любой чат или Избранное.
   - Нажмите на файл — NothingGram автоматически откроет фирменную шторку установки с предпросмотром архива, ИИ-аудитом безопасности и кнопкой «Установить плагин».

2. **Из локального хранилища:**
   - Перейдите в **Настройки -> Плагины**.
   - Нажмите **«+»** в правом верхнем углу экрана и выберите файл `.nplug`.
   - Либо просто скопируйте папку с плагином в директорию `/NothingGram/plugins/` на устройстве.
