<div align="center">

# ( NOTHING ) GRAM

**A Telegram client forged in Nothing OS aesthetics, Material 3, and an open hybrid plugin engine.**

[English](#english) • [Русский](#русский)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-red.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Version](https://img.shields.io/badge/Version-v0.2.4.1_(1287)-D71921.svg)](https://github.com/kaktus-stack/NothingGram/releases/tag/v0.2.4.1)
[![CI/CD Build](https://github.com/kaktus-stack/NothingGram/actions/workflows/build-apk.yml/badge.svg)](https://github.com/kaktus-stack/NothingGram/actions/workflows/build-apk.yml)
[![Platform](https://img.shields.io/badge/Platform-Android-black.svg?logo=android)](#tech-stack)
[![Style](https://img.shields.io/badge/Style-Nothing_OS_%2B_Material_3-lightgrey.svg)](#features)

</div>

---

<a name="english"></a>
## 🌐 English

### 🔴 Philosophy & Vision
**NothingGram** is an experimental open-source Telegram client for Android. It bridges the iconic, retro-futuristic dot-matrix visual identity of **Nothing OS** with modern **Material Design 3** expressiveness, accompanied by a developer-friendly in-process plugin architecture.

### 🔴 Key Highlights
- **( NDOT ) Design Language**:
  - Signature typography (NDot / NType) for titles, counters, and metadata.
  - Frosted liquid glass (серое матовое стекло) with dynamic noise/grain AGSL shaders.
  - Minimalist monochromatic palette: AMOLED black, pure white, and Nothing signature red accents.
- **Material 3 Expressiveness**:
  - Dynamic progress indicators for downloads and uploads.
  - Modern switches, sliders, chips, and bottom sheets.
- **Hybrid In-Process Plugin Engine**:
  - **Python (via Chaquopy)**: Write userbots, parsers, and quick automation scripts on the fly.
  - **Java / Kotlin (DEX)**: High-speed plugins with direct access to Telegram internal memory, TDLib/Mtproto methods, and UI hierarchy.
- **NothingGram Gifts & Device Badges**:
  - Collectible gifts with 3D interlocking orbits around avatars (chats, profiles, and settings).
  - Connected phone model badge next to nicknames.
- **Liquid Glass Studio & Edge Motion**:
  - Unified glass rules across chat list header, folder tabs, and floating bottom navigation bar.
  - Hardware-accelerated scroll-edge animations with tactile feedback and automatic wake alignment.
- **Built-in Extras & Stability**:
  - New Year 2026→2027 pixel-art quest event, Space Shooter mini-game with persistent upgrades, native Canvas typing animations (zero Pine `View.draw` hooks), and opt-in crash reporter (`NothingCrashReporter`) with Android 17 (API 37) Pine ART safety guard.
- **🔴 Revolutionary `.nplug` Ecosystem & AI Code Auditor**:
  - Tap any `.nplug` file in any chat to open the frosted glass installation sheet.
  - Inspect plugin archive contents and source code on the fly.
  - **Integrated AI Security Auditor** (bring your own OpenAI / DeepSeek / Gemini API key): One-click AI scanning of plugin source code before installation to detect token stealers, spyware, or malicious background queries.

### 🔴 Open Source & Copyleft
This project is licensed under the **GNU General Public License v3.0 (GPLv3)**. 
> If you fork or distribute modified versions of this software, you **must** keep your code free and open under the same license terms. Copyleft protects developer freedom!

---

<a name="русский"></a>
## 🇷🇺 Русский

### 🔴 Философия и Концепция
**NothingGram** — экспериментальный форк Telegram для Android с открытым исходным кодом. Он сочетает в себе узнаваемую точечную эстетику **Nothing OS**, выразительность **Material 3** и мощную гибридную систему плагинов с правами приложения.

### 🔴 Ключевые особенности
- **Стиль Nothing OS**:
  - Фирменная типографика (шрифты NDot / NType) в заголовках, таймкодах и счетчиках.
  - Полупрозрачное «жидкое» матовое стекло (frosted glass) с характерной рябью/шумом на базе нативных AGSL шейдеров.
  - Монохромная палитра: глубокий AMOLED-черный, чистый белый и акцентный красный цвет Nothing.
- **Material 3**:
  - Обновлённые прогресс-бары для скачивания файлов и кэша.
  - Современные переключатели, ползунки и скругленные карточки.
- **Гибридный движок плагинов**:
  - **Python (через Chaquopy)**: Написание скриптов, быстрых юзерботов и триггеров на лету.
  - **Java / Kotlin (DEX)**: Полноценные производительные плагины, работающие прямо в памяти клиента с доступом к внутренним методам Telegram (`MessagesController`, сетевой стек, хуки интерфейса).
- **Подарки NothingGram и бейджи устройств**:
  - Коллекционные подарки с 3D-орбитами вокруг аватарок (в чатах, профиле и настройках).
  - Отображение модели телефона рядом с ником.
- **Liquid Glass Studio и Edge Motion**:
  - Единые правила матового стекла для шапки чатов, вкладок папок и нижней панели.
  - Плавная краевая анимация списка чатов с тактильным откликом и автовыравниванием после блокировки/разблокировки экрана.
- **Встроенные фишки и стабильность**:
  - Новогодний пиксельный квест 2026→2027, мини-игра про космос с прокачкой, нативные Canvas-анимации печати (без Pine-хуков `View.draw`) и опциональный краш-репортер (`NothingCrashReporter`) с защитой от крашей Pine ART-хуков на Android 17 (API 37).
- **🔴 Экосистема `.nplug` и встроенный ИИ-Аудитор Безопасности**:
  - Нажатие на файл `.nplug` в чате открывает всплывающую стеклянную панель установки.
  - Предпросмотр дерева файлов архива и исходного кода плагина.
  - **ИИ-Аудит Кода** (подключение своего API-ключа ChatGPT / DeepSeek / Gemini): проверка плагина одной кнопкой перед установкой на предмет стилеров токенов, скрытых сетевых запросов и вредоносного кода!

### 🔴 Открытый код и Лицензия
Проект распространяется под лицензией **GNU General Public License v3.0 (GPLv3)**.
> **Берите, пользуйтесь и форкайте на здоровье, но держите свой код открытым!** Любые форки и модификации обязаны публиковать свои исходники под этой же свободной лицензией.

---

## 🛠 Tech Stack / Стек технологий

- **Platform**: Android (Min SDK 26+, Target SDK 34+)
- **Core Base**: Telegram Android / MTProto
- **Languages**: Kotlin, Java, Python (Chaquopy), C++ (NDK)
- **UI**: Android Views, Material Design 3, AGSL Shaders

---

<div align="center">
<sub>Crafted with passion by <a href="https://github.com/kaktus-stack">kaktus-stack</a></sub>
</div>
