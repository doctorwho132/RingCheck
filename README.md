# 響查 RingCheck

Android 10+（API 29+）來電自動辨識與防詐騙提醒應用程式，採用原生 **Kotlin + Jetpack Compose（Material 3）** 開發。

## 核心特色

- **僅提示、不攔截**：使用官方 `CallScreeningService`，來電一律正常響鈴由使用者自行決定是否接聽。
- **最不打擾懸浮視窗**：響鈴時於螢幕上方顯示高對比、可上下拖曳的辨識卡片；透過 `TelephonyCallback` / `PhoneStateListener` 偵測接聽或掛斷後立即自動關閉。
- **7 大台灣公開資料源（總計 63,400+ 筆真實號碼，GitHub Actions 每日清洗＋CDN 高速分發）**：
  - `community-spam.json`（預設開啟）：社群反詐與騷擾黑名單（支援 App 內一鍵投稿 GitHub Issue，貼上 `approved` 標籤自動收錄）。
  - `telemarketing-cs.json`（預設開啟）：NCCC 銀行信用卡授權專線、各大銀行／保險／電信／電商／物流官方客服與電銷專線（150+ 筆）。
  - `banks.json`（預設開啟）：金管會全台銀行與金融機構（4,300+ 筆，支援偵測 `+886` 變造冒用銀行來電）。
  - `gov-public.json`（預設開啟）：中華郵政營業據點、警政署分局與全國消防應變單位（1,500+ 筆）。
  - `schools.json`（預設開啟）：教育部全台大專校院、高中職、國中與國小聯絡電話（3,900+ 所）。
  - `merchants.json`（預設關閉，一鍵開啟）：交通部觀光署全台餐飲與旅宿商家（19,600+ 筆）。
  - `medical.json`（預設關閉，一鍵開啟）：健保署全台醫院、診所與藥局（33,700+ 筆）。
- **積極高風險號段離線警示 ＋ NCC 電信業者辨識**：
  - 偵測 `+886` 變造國內號碼、高風險境外國碼（`+855`/`+95`/`+856`/`+63`/`+86`/`+852`）、`070` VoIP 網路電話、`0203`/`0204` 高額付費語音，並顯示台灣區碼與 NCC 原核配電信業者。
- **一鍵外部反查與可擴充線上 API**：
  - 查號頁與歷史紀錄內建一鍵 **Google 反查**、**Tellows 台灣反查** 與 **GitHub 社群回報**。
  - 線上查詢 API 原生支援一般 JSON 與 **Tellows JSON**，提供一鍵套用範本。

## 建置與測試

```bash
# 重新抓取與清洗所有台灣公開資料集
python3 scripts/build_datasets.py

# 執行單元測試
./gradlew testDebugUnitTest

# 編譯 Debug APK
./gradlew assembleDebug
```
