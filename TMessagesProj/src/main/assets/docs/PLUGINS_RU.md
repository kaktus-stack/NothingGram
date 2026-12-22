# NothingGram Plugin SDK 🔴

Современный SDK для разработки плагинов под NothingGram на чистом Python.  
Никакого громоздкого наследования от `BasePlugin` и бойлерплейта — только лаконичный код, полные права Android-приложения и неограниченные возможности управления Telegram.

---

## 1. Быстрый старт за 1 минуту

Создайте минимальный плагин всего из двух файлов:

### Шаг 1: `metadata.json`
```json
{
  "id": "my_first_plugin",
  "name": "Hello Nothing 🔴",
  "version": "1.0.0",
  "author": "@my_nickname",
  "author_url": "https://t.me/my_nickname",
  "description": "Мой первый плагин для NothingGram на Python."
}
```

### Шаг 2: `plugin.py`
```python
import nothinggram

# Кнопка в трёх точках любого чата
@nothinggram.on_chat_menu("Поздороваться 🔴")
def on_hello_click(chat_id):
    chat = nothinggram.get_chat(chat_id)
    nothinggram.bulletin("Привет из плагина!", f"Чат: {chat.title}")

# Команда /shrug
@nothinggram.on_command("shrug")
def on_shrug(msg):
    msg.text = r"¯\_(ツ)_/¯"
    return msg
```

### Шаг 3: Сборка пакета `.nplug`
Заархивируйте файлы в обычный ZIP с расширением `.nplug`:
```bash
zip -r my_first_plugin.nplug metadata.json plugin.py
```
Отправьте полученный `.nplug` в «Избранное» Telegram, нажмите на него и тапните **«Установить плагин»**. Готово!

---

## 2. Анатомия плагина и управление

Пакет `.nplug` — это стандартный ZIP-архив следующей структуры:
```
my_plugin.nplug
├── metadata.json       # Обязательный манифест
├── plugin.py           # Основной исполняемый код Python
└── icon.png            # Опциональная иконка (48x48+ px)
```

### Поля `metadata.json`:
* `id` — уникальный идентификатор (латиница, цифры, `_`).
* `name` — название плагина в интерфейсе NothingGram.
* `version` — версия по SemVer (например, `"1.0.0"`).
* `author` — имя автора или никнейм.
* `author_url` — ссылка на Telegram автора или репозиторий.
* `description` — подробное описание возможностей.

### Управление установленными плагинами:
В **Настройки -> [ NOTHING ] ПЛАГИНЫ**:
* **Быстрое переключение:** тумблер справа включает/отключает плагин мгновенно.
* **Долгое зажатие карточки плагина:** открывает меню с тремя действиями:
  1. ℹ️ **«Описание и файлы»** — просмотр манифеста, системных путей и всех файлов плагина с их размерами.
  2. ↗️ **«Поделиться плагином»** — мгновенный экспорт установленного плагина обратно в `.nplug` для отправки в чаты или Избранное.
  3. 🗑️ **«Удалить плагин»** — безопасное удаление плагина с устройства.

---

## 3. Перехват и изменение сообщений

### 3.1. Перехват исходящих сообщений: `@nothinggram.on_send`
Позволяет читать, изменять или отменять любые исходящие сообщения перед отправкой:

```python
import nothinggram

@nothinggram.on_send
def modify_outgoing(msg):
    # Добавляем подпись или автозамену
    if ":heart:" in msg.text:
        msg.text = msg.text.replace(":heart:", "❤️")

    # Отмена отправки запрещенных фраз
    if "секретный пароль" in msg.text.lower():
        nothinggram.bulletin("Отправка отменена", "Сообщение содержит конфиденциальные данные")
        msg.cancel()

    return msg
```

### 3.2. Собственные команды: `@nothinggram.on_command`
Регистрирует команды с префиксом `/` или `.`:

```python
import nothinggram

@nothinggram.on_command("reverse")
def cmd_reverse(msg):
    # Пользователь ввел: /reverse Привет
    parts = msg.text.split(maxsplit=1)
    if len(parts) > 1:
        msg.text = parts[1][::-1]
    return msg
```

---

## 4. Кнопки в меню чата (три точки)

Плагин может добавлять свои пункты в верхнее контекстное меню (3 точки) любого чата Telegram с помощью декоратора `@nothinggram.on_chat_menu`:

```python
import nothinggram

@nothinggram.on_chat_menu("Статистика чата")
def show_chat_stats(chat_id):
    chat = nothinggram.get_chat(chat_id)
    total_messages = chat.count_messages()
    
    nothinggram.alert(
        "[ NOTHING ] СТАТИСТИКА",
        f"Чат: {chat.title}\n"
        f"Всего сообщений: {total_messages:,}\n"
        f"ID диалога: {chat.id}"
    )
```

---

## 5. Визуал и темы Telegram

NothingGram предоставляет плагинам полный контроль над визуальным оформлением Telegram!

### 5.1. Управление Nothing Visuals (`nothinggram.visuals`)
```python
import nothinggram

# Включение или выключение снегопада в чатах
nothinggram.visuals.snowflakes = True           # или set_snowflakes(True)
is_snow = nothinggram.visuals.snowflakes

# Настройка скругления интерфейса (от 0 до 28 dp)
nothinggram.visuals.corner_radius = 16          # или set_corner_radius(16)

# Настройка масштаба стикеров в чатах (от 0.5 до 2.0)
nothinggram.visuals.sticker_size = 1.3          # или set_sticker_size(1.3)
```

### 5.2. Динамическое изменение цветов темы (`nothinggram.theme`)
Мгновенно меняет цвета элементов Telegram прямо во время работы (интерфейс перерисовывается сразу):

```python
import nothinggram

# Перекрашиваем исходящие сообщения в фирменный красный Nothing Red:
nothinggram.theme.set_color("chat_outBubble", "#D71921")

# Перекрашиваем верхний бар (ActionBar):
nothinggram.theme.set_color("actionBarDefault", 0xFF000000)

# Получаем текущий цвет элемента темы:
bubble_color = nothinggram.theme.get_color("chat_inBubble")
```

### 5.3. Фирменные всплывающие плашки (`nothinggram.bulletin`)
Вместо серых Android Toast вызывайте фирменные анимированные уведомления Telegram:

```python
nothinggram.bulletin("Настройки применены", "Тема переключена на Nothing Red")
```

---

## 6. Свой интерфейс и замена компонентов TG

Плагины могут создавать **произвольные Android View**, внедрять собственные панели, виджеты и баннеры или заменять штатные компоненты Telegram!

### 6.1. Собственный BottomSheet с кастомным интерфейсом
```python
import nothinggram

def open_my_panel():
    ctx = nothinggram.get_app_context()
    
    LinearLayout = nothinggram.jclass("android.widget.LinearLayout")
    TextView = nothinggram.jclass("android.widget.TextView")
    Button = nothinggram.jclass("android.widget.Button")

    panel = LinearLayout(ctx)
    panel.setOrientation(LinearLayout.VERTICAL)

    title = TextView(ctx)
    title.setText("Моя кастомная панель управления")
    title.setTextColor(0xFFFFFFFF)
    panel.addView(title)

    btn = Button(ctx)
    btn.setText("Включить снег ❄️")
    # Добавляем обработчик и показываем экран
    nothinggram.ui.show_bottom_sheet("Управление плагином", panel)
```

### 6.2. Внедрение оверлея / плавающего виджета (`nothinggram.ui.add_overlay`)
Добавляет плавающий баннер или кнопку прямо поверх активного экрана Telegram:

```python
import nothinggram

ctx = nothinggram.get_app_context()
TextView = nothinggram.jclass("android.widget.TextView")

banner = TextView(ctx)
banner.setText("🔴 Активен режим Nothing")
banner.setTextColor(0xFFFFFFFF)
banner.setBackgroundColor(0xD9D71921)
banner.setPadding(30, 15, 30, 15)

# Добавляем внизу экрана с отступом 80dp
nothinggram.ui.add_overlay(banner, gravity="bottom_center", margin_bottom=80)
```

### 6.3. Замена существующих компонентов Telegram (`nothinggram.ui.replace`)
Вы можете найти любой View на активном экране и заменить его на свой собственный:
```python
root = nothinggram.ui.root_view
# old_view = root.findViewById(...)
# nothinggram.ui.replace(old_view, my_new_view)
```

---

## 7. Сеть, файловая система и асинхронность

Плагины обладают **всеми системными правами приложения** (`android.permission.*`):
* Доступ в сеть (`urllib.request`, `requests`, `socket`, WebSockets).
* Работа без системных окон загрузки и блокировок интерфейса.
* Буфер обмена (`nothinggram.copy(text)`).
* Тактильная отдача вибромотора (`nothinggram.vibrate(ms)`).

### Декоратор `@nothinggram.async_task`:
Любые сетевые запросы или тяжелые расчеты выполняйте в фоне, чтобы интерфейс чата не подтормаживал:

```python
import nothinggram
import urllib.request
import json

@nothinggram.async_task
def fetch_crypto_price(chat_id):
    url = "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd"
    try:
        req = urllib.request.Request(url, headers={'User-Agent': 'NothingGram'})
        with urllib.request.urlopen(req, timeout=5) as resp:
            data = json.loads(resp.read().decode())
            btc_price = data['bitcoin']['usd']
            nothinggram.bulletin("Курс Bitcoin", f"${btc_price:,} USD")
    except Exception as e:
        nothinggram.bulletin("Ошибка сети", str(e))

@nothinggram.on_command("btc")
def cmd_btc(msg):
    fetch_crypto_price(msg.chat_id)
    msg.cancel()
    return msg
```

---

## 8. Использование Java и загрузка DEX/JAR байткода ⚡

NothingGram использует встроенный движок **Chaquopy** (CPython, скомпилированный под Android ART с прямым JNI-мостом). Это даёт уникальное преимущество: код пишется на чистом Python, но работает **нативно внутри процесса приложения с прямым доступом к JVM/ART**.

### 1. Прямой вызов любых классов Java и Telegram
Вам не нужно писать вспомогательные обертки — любой класс Android или Telegram доступен в одну строку:

```python
import nothinggram

# Доступ к контроллерам Telegram
MessagesController = nothinggram.jclass("org.telegram.messenger.MessagesController")
UserConfig = nothinggram.jclass("org.telegram.messenger.UserConfig")

account = UserConfig.selectedAccount
controller = MessagesController.getInstance(account)
unread = controller.getTotalUnreadCount()
nothinggram.toast(f"Всего непрочитанных: {unread}")
```

### 2. Загрузка DEX/JAR байткода из файла
Если у вас есть скомпилированный код на Java/Kotlin (`.dex` или `.jar`), вы можете подключить его на лету:

```python
import nothinggram

# Загружаем байткод через Android DexClassLoader
loader = nothinggram.load_dex("/sdcard/Download/fast_calc.dex")
if loader:
    FastWorker = loader.loadClass("com.example.FastWorker")
    worker = FastWorker.newInstance()
    result = worker.calculateHeavyHash("test_data")
    nothinggram.alert("Результат из Java DEX", str(result))
```

### 3. Вшивание Java DEX прямо в Python-скрипт (Base64)
Чтобы плагин оставался одним компактным файлом без внешних зависимостей, байткод можно вшить в формате Base64:

```python
import nothinggram

# Скомпилированный .dex в виде base64 строки
DEX_BASE64 = "ZGV4CjAzNQC..."

loader = nothinggram.load_dex(DEX_BASE64)
if loader:
    NativeHelper = loader.loadClass("com.plugin.NativeHelper")
    NativeHelper.init()
```

---

## 9. Справочник API SDK

| Метод / Свойство | Назначение | Пример использования |
|---|---|---|
| `@nothinggram.on_send` | Декоратор перехвата исходящих сообщений | `@nothinggram.on_send def hook(msg): ...` |
| `@nothinggram.on_command(name)` | Регистрация команды чата (`/cmd`) | `@nothinggram.on_command('calc')` |
| `@nothinggram.on_chat_menu(title)` | Кнопка в меню 3 точек чата | `@nothinggram.on_chat_menu('Статистика')` |
| `nothinggram.send(chat_id, text)` | Отправка сообщения в чат | `nothinggram.send(chat_id, 'Привет')` |
| `nothinggram.edit(chat_id, id, text)` | Редактирование сообщения | `nothinggram.edit(chat_id, msg_id, 'Текст')` |
| `nothinggram.delete(chat_id, id)` | Удаление сообщения из чата | `nothinggram.delete(chat_id, msg_id)` |
| `nothinggram.bulletin(title, sub)` | Всплывающее анимированное уведомление | `nothinggram.bulletin('Готово', 'Сохранено')` |
| `nothinggram.alert(title, text)` | Модальное окно Telegram с кнопкой OK | `nothinggram.alert('Заголовок', 'Текст')` |
| `nothinggram.get_chat(chat_id)` | Объект чата с методом `.count_messages()` | `chat = nothinggram.get_chat(chat_id)` |
| `nothinggram.visuals.snowflakes` | Включение/выключение снега в чатах | `nothinggram.visuals.snowflakes = True` |
| `nothinggram.visuals.corner_radius` | Радиус скруглений UI (0-28 dp) | `nothinggram.visuals.corner_radius = 16` |
| `nothinggram.visuals.sticker_size` | Масштаб стикеров в чатах (0.5-2.0) | `nothinggram.visuals.sticker_size = 1.2` |
| `nothinggram.theme.set_color(k, c)` | Мгновенная смена цвета темы Telegram | `nothinggram.theme.set_color('chat_outBubble', '#D71921')` |
| `nothinggram.ui.show_bottom_sheet()` | Показ BottomSheet с кастомным View | `nothinggram.ui.show_bottom_sheet('Меню', v)` |
| `nothinggram.ui.add_overlay()` | Вставка оверлея / виджета на экран | `nothinggram.ui.add_overlay(view, 'bottom_center')` |
| `nothinggram.ui.replace(old, new)` | Замена штатного компонента Telegram | `nothinggram.ui.replace(old_view, new_view)` |
| `nothinggram.load_dex(source)` | Загрузка Java DEX/JAR байткода | `loader = nothinggram.load_dex('/path/to.dex')` |
| `nothinggram.copy(text)` | Копирование текста в буфер обмена | `nothinggram.copy('Секретный ключ')` |
| `nothinggram.vibrate(ms)` | Тактильная отдача устройства | `nothinggram.vibrate(50)` |
| `nothinggram.jclass(name)` | Импорт любого Java/Android класса | `View = nothinggram.jclass('android.view.View')` |
| `@nothinggram.async_task` | Декоратор фонового выполнения | `@nothinggram.async_task def bg(): ...` |
| `nothinggram.run_on_ui(func)` | Вызов функции в UI потоке Android | `nothinggram.run_on_ui(update_widget)` |
| `nothinggram.log(text)` | Вывод в Android Logcat `[NothingPlugin]` | `nothinggram.log('Debug info')` |


## Обновление SDK v0.2.0 — Визуалы, UI-хелперы, Сеть, Чаты, HTTP и Таймеры

В версии NothingGram v0.2.0 Python SDK (`import nothinggram`) существенно расширен — теперь доступны прямые вызовы для визуальных плагинов, светлой/тёмной темы и технических/сетевых инструментов без сложных JNI/рефлекшн обходов.

### Визуалы и Жидкое стекло (`nothinggram.visuals`)
| Свойство / метод | Тип | Описание |
|---|---|---|
| `visuals.motion_blur` | `bool` | Включить / выключить Motion Blur (C++ расчёт + RenderEffect) |
| `visuals.motion_blur_intensity` | `float` | Сила размытия (1–50) |
| `visuals.motion_blur_mode` | `int` | `0` Направленный, `1` Кинетика + Stretch, `2` Мягкий |
| `visuals.particle_style` | `int` | `0` Снег, `1` Сакура, `2` Матрица, `3` Дождь, `4` Листья |
| `visuals.particle_count` | `int` | Количество частиц (20–300) |
| `visuals.particle_speed` / `particle_size` | `float` | Множители скорости и размера |
| `visuals.liquid_glass` | `bool` | Включить / выключить оптический шейдер стекла |
| `visuals.glass_alpha` / `glass_blur` / `glass_refraction` / `glass_ior` | `float` | Параметры жидкого стекла |
| `visuals.glass_preset(id)` | `int` | `0` Кристалл, `1` Баланс, `2` Матовое, `3` Дым |
| `visuals.font_choice` | `int` | `0` NType 82, `1` Onest, `2` Geist, `3` Системный |

### Тема и быстрые UI-компоненты (`nothinggram.theme`, `nothinggram.ui`)
```python
import nothinggram

@nothinggram.on_chat_menu("Инфо и стиль")
def show_info(chat_id):
    info = nothinggram.chat.info(chat_id)
    card = nothinggram.ui.create_card()
    card.addView(nothinggram.ui.create_text(info.get("title", "Чат"), size_dp=16, bold=True))
    card.addView(nothinggram.ui.create_text(
        f"Тема: {'тёмная' if nothinggram.theme.is_dark else 'светлая'}",
        size_dp=13, color_token="muted"
    ))
    card.addView(nothinggram.ui.create_button("Включить стекло Кристалл", lambda: nothinggram.visuals.glass_preset(0)))
    nothinggram.ui.show_bottom_sheet("NothingGram v0.2.0", card)
```

Доступные токены `theme.color(token)`: `"bg"`, `"surface"`, `"card"`, `"elevated"`, `"pill"`, `"text"`, `"secondary"`, `"muted"`, `"accent"`, `"border"`, `"divider"`, `"glass"`. Также доступны `theme.dp(v)`, `theme.sp(v)` и `theme.round_bg(fill, radius_dp, stroke_color, stroke_dp)`.

### Технические, сеть и MTProto (`nothinggram.tech`)
- `tech.network_info()` — словарь с текущими настройками скачивания/отправки.
- `tech.set_download(chunk_kb=512, requests=8, big_mb=5)` — тонкая настройка загрузки.
- `tech.set_upload(chunk_kb=256, requests=8, connections=6, buffer_mb=6)` — тонкая настройка отправки.
- `tech.preset(0..4)` — пресеты (Стандарт / Баланс / Быстро / Ультра / Макс).
- `tech.app_version`, `tech.android_sdk`, `tech.is_ghost`, `tech.is_screen_on`, `tech.is_foreground`, `tech.pulse(ms)`.

### Чаты, редактирование, пересылка, HTTP и таймеры
- `nothinggram.edit(chat_id, msg_id, new_text)` — теперь реально редактирует сообщение через MTProto!
- `nothinggram.chat.info(chat_id)` / `chat.user(user_id)` / `chat.reply(chat_id, msg_id, text)` / `chat.forward(from_id, to_id, msg_id)`.
- `@nothinggram.on_receive` — теперь вызывается на все входящие сообщения (`msg.chat_id`, `msg.message_id`, `msg.text`, `msg.sender_id`, `msg.is_outgoing`).
- `nothinggram.http.get(url)` / `http.post_json(url, data)` — вызывать внутри `@nothinggram.async_task`.
- `tid = nothinggram.set_interval(fn, ms)` / `nothinggram.clear_interval(tid)` — автоматически останавливается при выгрузке плагина.
