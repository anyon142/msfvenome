# MSFVENOME v19.6 — Android Security, Privacy & AI Browser Suite

[![License: MIT](https://img.shields.io/badge/License-MIT-purple.svg)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Obtainium-Install%20from%20GitHub-blue.svg)](https://apps.obtainium.im/redirect?r=obtainium://add/https://github.com/anyon142/msfvenome)

**MSFVENOME** is an advanced Android privacy browser, network/DNS firewall, Shizuku system controller, OSINT workbench, and multi-model AI assistant built with **Kotlin 2.2 (Jetpack Compose Material 3)**, **Java 17**, and **Mozilla GeckoView**.

---

## Screenshots

| Shield & Forensics | System Dashboard | Portal Browser |
| :---: | :---: | :---: |
| ![Shield](screenshots/shield.jpg) | ![System](screenshots/system.jpg) | ![Portal](screenshots/portal.jpg) |

| AI Studio & Shizuku Agent | Settings & Vault + Glass Orb |
| :---: | :---: |
| ![AI Studio](screenshots/ai_studio.jpg) | ![Settings](screenshots/settings.jpg) |

---

## Core Architecture & Modules

### 1. Portal Browser (`GeckoView` + `msf_shield`)
- **Mozilla GeckoView** engine with custom `msf_shield` WebExtension (ad/tracker blocking & Canvas/WebGL/Audio anti-fingerprinting).
- **Privacy & Browsing Modes:** Ghost Mode, Strict Tracking Protection (`ETP Strict`), Cloudflare Turnstile Fix (`CF Fix`), Clean Links (`utm_`/`fbclid` stripping), Isolated Tab Containers, Desktop Mode, Reader Mode (+ TTS), and Fullscreen.
- **Start Hub & Tab Manager:** Tall live tab cards, Private Tabs, Restore Closed Tabs, Sleeping Tabs, History, Bookmarks, Download Center, and Website Permission Manager.
- **LocalPortalServer:** Loopback-bound local server hosting the built-in OSINT & utility launchpad.

### 2. Shield & Network Engine
- **Local DNS VPN (`LocalDnsVpnService`):** On-device packet filtering with customizable blocklists (AdGuard, Hagezi, StevenBlack, URLhaus, PhishTank, EasyList/EasyPrivacy, etc.).
- **Private DNS & Diagnostics:** Quick DNS switching (AdGuard / Cloudflare / Quad9 / Custom), DoH / IPv4 / IPv6 status, DNS/WebRTC Leak Auditor, ShizuWall no-VPN per-app firewall (`OEM_DENY_3`), and LAN /24 Scanner.

### 3. System Dashboard (Jetpack Compose)
- **Live 0.5s Telemetry:** Real-time RAM, Storage, CPU (usage & MHz), and GPU monitoring.
- **1-Tap Optimization:** Purge RAM (`am kill-all` via Shizuku) and Fast Cache Clean across installed packages (`pm trim-caches`).
- **Shizuku (`uid=2000`) Toolkit:** App Manager, System Debloater, Split APK Installer, Battery HAL & Thermal, UFS FSTRIM & ART Turbo, Display Hz & Animation scales.

### 4. OSINT & Security Vaults
- **VirusTotal v3 Integration:** Encrypted API key storage (`AndroidKeyStore` AES-256-GCM) with URL, Domain, IPv4, File Hash, and upload scanning.
- **Forensic & Security Tools:** APK Tracker/Manifest Scanner, Image EXIF/GPS Wiper, 3-Pass File Shredder, TOTP 2FA Vault, Encrypted Password & Cookie Vaults, and Zero-Knowledge Backup.

### 5. Standalone AI Studio & Floating Glass Orb
- **Multi-Provider Failover:** OpenRouter, Groq, Google Gemini, FreeLLMAPI, and Custom OpenAI-compatible endpoints with automatic 429/503/timeout fallback and Health Monitor.
- **Usage Bar & Active Model Tracking:** Live active provider/model display, token counter, and API rate-limit/latency telemetry.
- **Multi-Chat, Keep Memory & Auto Pool:** Multiple saved chat threads, Markdown export, cross-chat persistent memory, and automatic cycling across configured models.
- **Shizuku Agent (`Auto-Loop`):** Safe read-only Android shell inspection loop with live thinking trace and manual approval cards for write/uninstall commands.
- **Floating Glass AI Orb:** Draggable glassmorphic assistant overlay specialized for the active screen (`Shield`, `System`, `Portal`, `OSINT`, `Settings`).

---

## Tech Stack
- **Languages:** Kotlin 2.2.10, Java 17
- **UI:** Jetpack Compose (Material 3) + Android Views
- **Browser Engine:** Mozilla GeckoView
- **Networking:** OkHttp 4
- **Elevated Shell:** Shizuku (`rish` / `uid=2000`)
- **CLI Companion:** `cli/msfvenome_cli.py`

---

## Build Instructions

1. Open the project in Android Studio or build via Gradle:
   ```bash
   ./gradlew assembleDebug
   ```
   *(On Termux/Android ARM64, configure `local.properties` and `android.aapt2FromMavenOverride` in `gradle.properties` as needed for your local SDK/aapt2.)*

2. The compiled debug APK will be generated at:
   `app/build/outputs/apk/debug/app-debug.apk`

> **Note:** API keys (VirusTotal, OpenRouter, Groq, Gemini) and `debug.keystore` / `local.properties` are excluded from version control via `.gitignore`.
