# 響查 RingCheck

Android 10+（API 29+）來電自動辨識與防詐騙提醒應用程式，採用原生 **Kotlin + Jetpack Compose（Material 3）** 開發。

## 核心特色

- **僅提示、不攔截**：使用官方 `CallScreeningService`，來電一律正常響鈴由使用者自行決定是否接聽。
- **最不打擾懸浮視窗**：響鈴時於螢幕上方顯示高對比、可上下拖曳的辨識卡片；透過 `TelephonyCallback` / `PhoneStateListener` 偵測接聽或掛斷後立即自動關閉，不彈出通話後干擾視窗。
- **未授權降級通知**：若未授予懸浮視窗權限，自動退回高優先彈出通知（Heads-up Notification），並於通話結束自動撤銷。
- **多資料源自動更新（每日 GitHub Actions 清洗＋CDN 高速分發）**：
  - `community-spam.json`（預設開啟）：社群反詐／電銷與常見客服清單。
  - `banks.json`（預設開啟）：金管會全台銀行與金融機構（4,300+ 筆，支援偵測 `+886` 變造冒用銀行來電）。
  - `gov-public.json`（預設開啟）：中華郵政全國營業據點、警政署分局聯繫窗口與全國消防應變單位（1,500+ 筆）。
  - `medical.json`（預設關閉，可手動一鍵開啟）：健保署全台醫院、診所與藥局（33,000+ 筆）。
  - 支援在 App 內各自開關、單獨同步、新增自訂 JSON／CSV URL，以及「僅 Wi-Fi 自動同步」。
  - 嚴格衝突優先順序：`本機自訂標記 > 社群反詐／電銷 > 官方機構庫`，重新同步絕不覆蓋自訂標記。
- **離線號碼分析與可擴充線上 API**：
  - 支援台灣區碼、NCC 行動門號原核配電信業者（中華電信／台灣大哥大／遠傳電信）、免付費／070 VoIP、境外國碼與異常 `+886` 變造啟發式警示。
  - 支援選用自訂線上查詢 API（URL 範本 `{number}` / `{raw}`、選填 Header、可調逾時），響鈴中並行查詢並原地更新與快取。

## 建置與測試

需求：JDK 17+（已於 OpenJDK 21 驗證）、Android SDK API 35。

```bash
# 更新台灣公開資料集 JSON
python3 scripts/build_datasets.py

# 執行單元測試
./gradlew testDebugUnitTest

# 編譯 Debug APK
./gradlew assembleDebug
```
