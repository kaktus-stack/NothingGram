# Документация по разработке плагинов для NothingGram (.nplug)

> **Версия спецификации:** 1.0.0  
> **Формат пакета:** `.nplug` (ZIP-архив)  
> **Среда выполнения:** Python 3 (Chaquopy) + Java/Kotlin Bridge  
> **Официальный репозиторий:** [github.com/kaktus-nothing/NothingGram](https://github.com/kaktus-nothing/NothingGram)  
> **Официальный канал:** [@NothingGram_off](https://t.me/NothingGram_off)

---

## 1. Введение

**NothingGram Plugins** — это расширяемая компонентная система для клиента NothingGram на Android, позволяющая добавлять новые функции, команды, автоматизацию и визуальные элементы с использованием Python и Java API с полным доступом к возможностям приложения и аппаратным фишкам Nothing Phone (включая Glyph Interface).

### Возможности плагинов
* **Перехват сообщений**: фильтрация, автоматическое редактирование текста перед отправкой, отмена/блокировка отправки.
* **Входящие события**: реакция на входящие сообщения, посты в каналах и уведомления.
* **Пользовательские команды**: создание дот-команд (например, `.ping`, `.ai`, `.sh`, `.calc`).
* **Контекстные меню**: добавление собственных пунктов в меню сообщений, боковую панель (Drawer) и шапку чатов.
* **Отправка и редактирование**: программная отправка сообщений, реакций, медиафайлов и удаление сообщений от имени пользователя.
* **Интеграция с Glyph и аппаратными датчиками**: подсветка глифов Nothing Phone и воспроизведение системных звуков.
* **Локальные настройки**: сохранение параметров плагина с автоматической синхронизацией.

---

## 2. Структура пакета `.nplug`

Пакет плагина представляет собой обычный **ZIP-архив** с расширением `.nplug`. Внутри архива должны находиться:

```
my_plugin.nplug
├── metadata.json       (ОБЯЗАТЕЛЬНО: манифест плагина)
├── icon.png            (РЕКОМЕНДУЕТСЯ: иконка плагина в форме сквиркла)
├── plugin.py           (ОБЯЗАТЕЛЬНО: основной скрипт на Python)
├── requirements.txt    (ОПЦИОНАЛЬНО: список зависимостей для pip)
└── assets/             (ОПЦИОНАЛЬНО: дополнительные файлы, модули, звуки, .pyc)
```

### Поддерживаемые форматы иконок
Файл иконки в корне архива может иметь имя:
* `icon.png` (рекомендуется, 512x512 или 256x256 пикселей)
* `icon.jpg` / `icon.jpeg`
* `icon.webp`
* `icon.svg`
* `icon.gif`

В интерфейсе NothingGram иконка автоматически масштабируется и обрезается по форме фирменного сквиркла (полукруглого квадрата с радиусом 14dp).

---

## 3. Манифест `metadata.json`

Файл `metadata.json` описывает метаданные плагина, его автора и ссылки.

### Пример манифеста:

```json
{
  "id": "glyph_quick_reply",
  "name": "Glyph Quick Reply",
  "version": "1.0.0",
  "author": "@developer_tg",
  "author_url": "https://t.me/developer_tg",
  "description": "Автоматические быстрые ответы по командам и подсветка глифов при входящих сообщениях.",
  "requirements": [],
  "permissions": [
    "messages.read",
    "messages.send",
    "ui"
  ]
}
```

### Описание полей:

| Поле | Тип | Обязательное | Описание |
|---|---|---|---|
| `id` | `string` | **Да** | Уникальный идентификатор плагина (только латиница, цифры, дефис и подчёркивание). Пример: `nothing_tools`. |
| `name` | `string` | **Да** | Отображаемое название плагина на плашке в настройках. |
| `version` | `string` | **Да** | Семантическая версия плагина (например, `1.0.0`, `2.1.4-beta`). |
| `author` | `string` | **Да** | Никнейм автора или команды (например, `@NothingGram_off` или `Nothing Developer`). |
| `author_url` | `string` | Нет | Кликабельная ссылка на автора (формат `https://t.me/...` или Telegram username). Отображается на карточке плагина в красном акцентном цвете Nothing Red. |
| `description` | `string` | **Да** | Краткое описание возможностей плагина (до 3 строк на карточке). |
| `requirements` | `array` | Нет | Список сторонних Python библиотек (например `["requests"]`). |
| `permissions` | `array` | Нет | Права приложения, требуемые плагину (`messages.read`, `messages.send`, `ui`, `network`, `files`). |

---

## 4. Архитектура и правила кода

1. **Открытый исходный код**: Основная логика плагина должна быть доступна в виде исходного кода на Python (`plugin.py`).
2. **Байткод и оптимизация**: Разработчикам разрешается включать скомпилированный байткод (`.pyc`) и бинарные вспомогательные файлы для ускорения вычислений или защиты проприетарных алгоритмов.
3. **Безопасность и AI-аудит**: NothingGram имеет встроенную систему предварительного аудита кода перед установкой через подключенную нейросеть, что гарантирует безопасность пользователей.

---

## 5. Python API Reference (`base_plugin.py`)

Каждый плагин в файле `plugin.py` наследуется от класса `BasePlugin`.

### Базовый шаблон `plugin.py`:

```python
from base_plugin import BasePlugin, HookResult, MenuItemType

class MyPlugin(BasePlugin):

    def on_plugin_load(self):
        """Вызывается при включении плагина или старте приложения."""
        self.log("Плагин успешно загружен!")
        # Регистрация хука отправки сообщений
        self.add_on_send_message_hook()

    def on_plugin_unload(self):
        """Вызывается при отключении плагина пользователем."""
        self.log("Плагин выгружен")

    def on_send_message_hook(self, account, params):
        """
        Перехват исходящего сообщения.
        Возвращает:
          - HookResult.DEFAULT: пропустить сообщение без изменений
          - HookResult.CANCEL: заблокировать отправку
          - HookResult(strategy=HookResult.MODIFY, params=params): изменить текст
        """
        message_text = params.get("message", "")
        
        # Пример: команда .ping
        if message_text.strip() == ".ping":
            params["message"] = "🏓 **Pong!** NothingGram Glyph Engine v1.0"
            return HookResult(strategy=HookResult.MODIFY, params=params)

        return HookResult.DEFAULT
```

### Жизненный цикл плагина:

* `on_plugin_load(self)`: инициализация структур данных, регистрация меню и хуков.
* `on_plugin_unload(self)`: освобождение ресурсов, очистка таймеров.
* `on_app_event(self, event_type)`: события `AppEvent.START`, `AppEvent.STOP`, `AppEvent.RESUME`, `AppEvent.PAUSE`.

### Перехват и отправка сообщений:

```python
# Регистрация хука
self.add_on_send_message_hook(priority=0)

# Клиент для отправки и редактирования
def send_custom_reply(self, peer_id, text):
    self.client.send_message(peer_id, text)

def edit_existing_message(self, peer_id, message_id, new_text):
    self.client.edit_message(peer_id, message_id, new_text)

def delete_messages(self, peer_id, message_ids):
    self.client.delete_messages(peer_id, message_ids)
```

### Добавление пунктов в меню:

```python
def on_plugin_load(self):
    self.add_menu_item(
        menu_type=MenuItemType.MESSAGE_CONTEXT_MENU,
        text="Спросить ИИ",
        on_click=self.handle_ai_ask
    )

def handle_ai_ask(self, context):
    selected_text = context.get("text", "")
    self.log(f"Пользователь выбрал текст: {selected_text}")
    # Вызов нейросети по API или вывод Bulletin-уведомления
```

### Настройки плагина:

```python
# Чтение настройки со значением по умолчанию
api_key = self.get_setting("custom_key", "default_value")

# Сохранение настройки
self.set_setting("custom_key", "sk-1234567890")
```

---

## 6. Примеры готовых плагинов

### Пример 1: Быстрый калькулятор команд `.calc`

```python
from base_plugin import BasePlugin, HookResult

class CalcPlugin(BasePlugin):
    def on_plugin_load(self):
        self.log("CalcPlugin готов к работе")
        self.add_on_send_message_hook()

    def on_send_message_hook(self, account, params):
        text = params.get("message", "").strip()
        if text.startswith(".calc "):
            expr = text[6:].strip()
            try:
                # Безопасное вычисление математического выражения
                res = eval(expr, {"__builtins__": None}, {})
                params["message"] = f"🔢 **Вычисление:** `{expr}`\n**Результат:** `{res}`"
                return HookResult(strategy=HookResult.MODIFY, params=params)
            except Exception as e:
                params["message"] = f"❌ Ошибка вычисления: `{e}`"
                return HookResult(strategy=HookResult.MODIFY, params=params)

        return HookResult.DEFAULT
```

### Пример 2: Автоответчик для упоминаний

```python
from base_plugin import BasePlugin, HookResult

class MentionResponderPlugin(BasePlugin):
    def on_plugin_load(self):
        self.log("MentionResponderPlugin активен")

    def on_update_hook(self, update_name, account, update):
        # Реагирует на входящие упоминания в беседах
        if update_name == "updateNewChannelMessage" or update_name == "updateNewMessage":
            # Анализ сообщения и реакция
            pass
        return HookResult.DEFAULT
```

---

## 7. Сборка и установка `.nplug`

### Сборка из терминала:
Перейдите в директорию с файлами вашего плагина и упакуйте их в архив:

```bash
cd /path/to/my_plugin
zip -r my_plugin.nplug metadata.json icon.png plugin.py
```

### Способы установки в NothingGram:
1. **Через настройки форка**:
   * Откройте **Настройки NothingGram** → **Плагины**
   * Нажмите **+ Установить .nplug** в правом верхнем углу или по кнопке на экране
   * Выберите файл `.nplug` через проводник Android.
2. **Через папку на телефоне**:
   * Скопируйте файл `.nplug` в папку `/sdcard/NothingGram/plugins/`
   * Откройте экран «Плагины» в приложении и нажмите значок «Обновить».
3. **Из чата Telegram**:
   * Отправьте `.nplug` файл в «Избранное» или любой чат, нажмите на файл и выберите «Установить плагин».

---

## 8. Обратная связь и сообщество разработчиков

* **Канал с новостями и релизами плагинов:** [@NothingGram_off](https://t.me/NothingGram_off)
* **GitHub репозиторий:** [github.com/kaktus-nothing/NothingGram](https://github.com/kaktus-nothing/NothingGram)
* По вопросам интеграции API создавайте Issues и Pull Requests в репозитории проекта!
