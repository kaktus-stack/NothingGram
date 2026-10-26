# NothingGram Plugin SDK 🔴

Официальная, подробная документация по разработке плагинов для NothingGram.  
Здесь нет тяжеловесных классов `BasePlugin`, сложных иерархий и громоздкого бойлерплейта: только чистый, лаконичный Python, прямой доступ к API Telegram и полные права Android-приложения.

---

## 1. Архитектура и философия

В NothingGram плагины разработаны с акцентом на простоту и неограниченную мощь:
1. **Чистый Python:** Никакого наследования классов. Вы просто импортируете `nothinggram` и используете декораторы (`@nothinggram.on_send`, `@nothinggram.on_command`) или обычные функции.
2. **Права уровня приложения (Full App Permissions):** Плагин исполняется прямо в процессе NothingGram (через встроенную среду Chaquopy). Он наследует все права приложения: полный доступ к интернету, файловой системе, буферу обмена, системным службам и внутренним объектам Telegram.
3. **Тихая работа с сетью:** Любые сетевые запросы из плагина (`urllib`, `requests`, `socket`) выполняются **без каких-либо всплывающих окон загрузки, спиннеров или блокировок интерфейса**. В Telegram диалог загрузки показывается только тогда, когда интерфейс сам его явно запрашивает. Системные сокеты Python работают совершенно бесшумно.
4. **Асинхронность из коробки:** Доступны декоратор `@nothinggram.async_task` и метод `nothinggram.run_async()`, гарантирующие, что сетевой обмен и тяжелые вычисления никогда не заморозят интерфейс чата.

---

## 2. Анатомия плагина

Плагин упаковывается в ZIP-архив с расширением `.nplug`:

```
my_plugin.nplug (обычный ZIP-архив)
├── metadata.json       # Обязательный манифест плагина
├── plugin.py           # Основной исполняемый код на Python
└── icon.png            # Опциональная иконка для отображения в списке
```

### 2.1. Манифест metadata.json

Каждый плагин обязан иметь в корне архива файл `metadata.json`:

```json
{
  "id": "magic_tools",
  "name": "Magic Tools 🔴",
  "version": "1.0.0",
  "author": "@kaktus_nothing",
  "author_url": "https://t.me/NothingGram_off",
  "description": "Шорткаты, автозамена текста, поиск погоды и перевод прямо в поле ввода."
}
```

* `id` — уникальный идентификатор плагина (латиница, цифры, дефисы и знаки подчеркивания).
* `name` — отображаемое название в интерфейсе.
* `version` — версия по SemVer (например, `1.0.0`).
* `author` — имя автора или никнейм.
* `author_url` — ссылка на Telegram-канал, чат или GitHub автора (при тапе на автора открывается этот URL).
* `description` — подробное описание того, что плагин умеет.

---

## 3. Установка и распространение плагинов

NothingGram поддерживает максимально бесшовный опыт установки:

### Способ 1: Прямо из любого чата Telegram (Рекомендуемый)
1. Отправьте файл `.nplug` в любой чат, канал или «Избранное».
2. Нажмите на прикрепленный файл `.nplug`.
3. NothingGram автоматически распознает плагин и откроет фирменное окно:
   - Название, версия, автор со ссылкой и описание.
   - Кнопка **«Просмотр файлов»** — позволяет изучить исходный код и манифест перед запуском.
   - Кнопка **«ИИ Аудит безопасности»** — проверяет код на потенциальные уязвимости.
   - Кнопка **«Установить плагин»** — устанавливает и мгновенно активирует плагин без перезапуска Telegram.

### Способ 2: Через Настройки NothingGram
1. Откройте **Настройки -> [ NOTHING ] ПЛАГИНЫ**.
2. Нажмите на иконку **«+»** в правом верхнем углу экрана.
3. Выберите `.nplug` файл в системном проводнике файлов.

### Способ 3: Ручная разработка на устройстве
Для быстрой отладки можно создать папку прямо на устройстве:
`/sdcard/NothingGram/plugins/my_plugin/`
Положите туда `metadata.json` и `plugin.py` — NothingGram подхватит его на лету.

### 3.1. Управление установленными плагинами (Контекстное меню)
При **долгом зажатии (Long-press)** на карточку любого установленного плагина открывается быстрое меню:
* **«Описание и файлы»** — открывает полный просмотр манифеста плагина, подробного описания, ссылки на автора, а также список всех файлов внутри пакета (`plugin.py`, `metadata.json`, иконки) с их размерами в байтах/КБ.
* **«Поделиться плагином»** — автоматически упаковывает установленный плагин обратно в `.nplug` и открывает системное меню Android / Telegram «Поделиться» (можно отправить в Избранное, друзьям или в канал).
* **«Удалить плагин»** — открывает диалог подтверждения и безопасно стирает плагин и его файлы с устройства.

---

## 4. Разработка: Модуль `nothinggram`

Весь интерфейс взаимодействия с клиентом доступен через стандартный импорт:
```python
import nothinggram
```

### 4.1. Перехват отправки сообщений: `@nothinggram.on_send`

Хук вызывается непосредственно перед отправкой текста пользователем в чат.

Объект сообщения `msg` содержит поля:
* `msg.text` — строка с текстом сообщения. Вы можете перезаписать её на любой другой текст.
* `msg.chat_id` — целочисленный идентификатор текущего диалога/чата.
* `msg.reply_to_id` — ID сообщения, на которое отвечает пользователь (или 0).
* `msg.cancel()` — отменяет отправку сообщения. Текст не улетит в чат, а строка ввода очистится.

#### Пример: Автозамена шорткатов и отмена отправки
```python
import nothinggram

@nothinggram.on_send
def filter_messages(msg):
    text = msg.text.strip()
    
    # Замена шортката на текстовый мем
    if text == ".shrug":
        msg.text = r"¯\_(ツ)_/¯"
        
    # Преобразование в CAPS
    elif text.startswith(".caps "):
        msg.text = text[6:].upper()
        
    # Отмена отправки и уведомление
    elif text == ".cancel":
        msg.cancel()
        nothinggram.toast("Отправка отменена плагином!")

    return msg
```

---

### 4.2. Регистрация кастомных команд: `@nothinggram.on_command`

Позволяет создавать собственные слэш- или точечные команды. Когда сообщение начинается с `/имя_команды`, вызывается зарегистрированный обработчик.

#### Пример: Команды переворота текста и быстрого калькулятора
```python
import nothinggram

@nothinggram.on_command("reverse")
def cmd_reverse(msg):
    # Пользователь ввел: /reverse Привет мир
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        msg.text = parts[1][::-1]
    return msg

@nothinggram.on_command("calc")
def cmd_calc(msg):
    # Пользователь ввел: /calc 25 * 40
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        expression = parts[1]
        try:
            # Безопасный расчет
            result = eval(expression, {"__builtins__": None}, {})
            msg.text = f"🧮 {expression} = {result}"
        except Exception as e:
            msg.text = f"Ошибка: {e}"
    return msg
```

---

### 4.3. Прямые методы API: Отправка, Редактирование, Удаление

Плагин может сам инициировать действия в Telegram:

| Метод | Описание | Пример |
|---|---|---|
| `nothinggram.send(chat_id, text, reply_to_id=0)` | Отправить новое сообщение в чат | `nothinggram.send(msg.chat_id, "Готово!")` |
| `nothinggram.edit(chat_id, message_id, new_text)` | Отредактировать существующее сообщение | `nothinggram.edit(msg.chat_id, 12345, "Обновлено")` |
| `nothinggram.delete(chat_id, message_id)` | Удалить сообщение из чата | `nothinggram.delete(msg.chat_id, 12345)` |
| `nothinggram.toast(text)` | Показать всплывающее системное уведомление | `nothinggram.toast("Статус обновлен")` |
| `nothinggram.bulletin(title, subtitle=None)` | Показать фирменную плавающую плашку Telegram Bulletin | `nothinggram.bulletin("Успешно", "Снег включен")` |
| `nothinggram.alert(title, text)` | Показать нативный Telegram диалог с кнопкой OK | `nothinggram.alert("Готово", "Задача выполнена")` |
| `nothinggram.get_chat(chat_id)` | Получить объект чата с подсчетом сообщений и свойствами | `chat = nothinggram.get_chat(chat_id)` |
| `nothinggram.copy(text)` | Скопировать текст в буфер обмена | `nothinggram.copy("API_TOKEN_123")` |
| `nothinggram.log(text)` | Записать строку в Android Logcat с тегом `[NothingPlugin]` | `nothinggram.log("Processing...")` |
| `nothinggram.vibrate(ms=50)` | Тактильная отдача / вибрация устройства | `nothinggram.vibrate(60)` |
| `nothinggram.get_current_user()` | Получить данные текущего пользователя Telegram | `user = nothinggram.get_current_user()` |
| `nothinggram.get_app_context()` | Получить Android `Context` приложения | `ctx = nothinggram.get_app_context()` |
| `nothinggram.jclass(class_name)` | Импортировать любой Java-класс Telegram / Android | `cls = nothinggram.jclass(...)` |

---

### 4.4. Управление визуалом и темами Telegram (`nothinggram.visuals` и `nothinggram.theme`)

Плагины могут напрямую изменять внешний вид Telegram, анимации, скругления и цвета на лету!

#### Модуль `nothinggram.visuals`
Управляет визуальными эффектами Nothing Visuals:
```python
import nothinggram

# 1. Включение или выключение снегопада в чатах
nothinggram.visuals.snowflakes = True          # или set_snowflakes(True)
current_snow = nothinggram.visuals.snowflakes  # проверка состояния

# 2. Управление глобальным радиусом скругления интерфейса (dp: от 0 до 28)
nothinggram.visuals.corner_radius = 16         # или set_corner_radius(16)

# 3. Управление масштабом стикеров в чатах (от 0.5 до 2.0)
nothinggram.visuals.sticker_size = 1.25        # или set_sticker_size(1.25)
```

#### Модуль `nothinggram.theme`
Динамическое изменение палитры цветов Telegram на лету (UI обновляется сразу):
```python
import nothinggram

# Поменять цвет исходящих сообщений на фирменный Nothing Red:
nothinggram.theme.set_color("chat_outBubble", "#D71921")

# Поменять цвет фона верхнего бара:
nothinggram.theme.set_color("actionBarDefault", 0xFF000000)

# Получить текущий цвет любого элемента темы:
color = nothinggram.theme.get_color("chat_inBubble")
```

---

## 5. Сетевые запросы и отсутствие окон загрузки

В NothingGram плагины имеют **полные сетевые права**:
* Доступ к любым сетевым протоколам: HTTP, HTTPS, WebSockets, raw TCP/UDP сокетам.
* Доступны стандартные библиотеки Python: `urllib.request`, `http.client`, `socket`, `json`.
* Никаких всплывающих окон загрузки! Сетевые вызовы Python не связаны с UI-потоком диалогов Telegram. Никакой спиннер или прогресс-бар на экране не появляется.

### 5.1. Как избежать микрофризов UI: `@nothinggram.async_task`

Если сетевой запрос выполняется долго (медленный сервер или слабый сигнал 4G), выполнение в основном потоке может вызвать подергивание анимации. Для фонового выполнения используйте декоратор `@nothinggram.async_task` или функцию `nothinggram.run_async`:

```python
import nothinggram
import urllib.request
import json

@nothinggram.async_task
def fetch_currency_rate(chat_id):
    url = "https://api.exchangerate-api.com/v4/latest/USD"
    try:
        req = urllib.request.Request(url, headers={'User-Agent': 'NothingGram'})
        with urllib.request.urlopen(req, timeout=5) as resp:
            data = json.loads(resp.read().decode())
            rub = data['rates']['RUB']
            eur = data['rates']['EUR']
            # Отправляем результат в чат прямо из фонового потока
            nothinggram.send(chat_id, f"💵 Курс USD:\n• RUB: {rub}\n• EUR: {eur}")
    except Exception as e:
        nothinggram.toast(f"Ошибка сети: {e}")

@nothinggram.on_command("rate")
def cmd_rate(msg):
    # Запускаем фоновый запрос без блокировки ввода
    fetch_currency_rate(msg.chat_id)
    # Отменяем отправку самого сообщения /rate
    msg.cancel()
    return msg
```

---

## 6. Права приложения и доступ к системным API Android

Поскольку плагин работает внутри NothingGram, он обладает **всеми правами приложения** (`android.permission.*`):
* `INTERNET` / `ACCESS_NETWORK_STATE` — свободный выход в сеть.
* `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` — работа с файлами на диске.
* `VIBRATE` — управление вибромотором для тактильной отдачи Nothing Glyph / Haptics.
* Буфер обмена (`ClipboardManager`) — чтение и запись.
* Доступ к базе данных и локальному кэшу.

### Прямой вызов Java-классов через `nothinggram.jclass`:

Вы можете получить доступ к любому внутреннему классу Telegram или Android SDK:

```python
import nothinggram

# Пример: чтение данных аккаунта через Telegram UserConfig
def show_my_account():
    UserConfig = nothinggram.jclass("org.telegram.messenger.UserConfig")
    current_account = UserConfig.selectedAccount
    user = UserConfig.getInstance(current_account).getCurrentUser()
    
    nothinggram.toast(f"Вы вошли как: {user.first_name} (ID: {user.id})")

# Пример: копирование через системный Android Clipboard
def copy_secret(text):
    nothinggram.copy(text)
    nothinggram.vibrate(30)
```

---

## 7. Жизненный цикл плагина: `on_load` и `on_unload`

Если плагину требуется инициализация (создание локального файла настроек, запуск таймера) или очистка ресурсов при отключении:

```python
import nothinggram

def on_load():
    nothinggram.log("Плагин успешно активирован!")
    nothinggram.toast("Magic Tools активен 🔴")

def on_unload():
    nothinggram.log("Плагин деактивирован!")
```

---

## 8. Отладка и просмотр логов

1. Подключите устройство через USB или Wi-Fi (`adb`).
2. Запустите фильтрацию логов по тегу `[NothingPlugin]`:
   ```bash
   adb logcat -s NothingPlugin:V
   ```
3. Все вызовы `nothinggram.log("...")`, а также необработанные исключения Python автоматически транслируются в этот лог.
