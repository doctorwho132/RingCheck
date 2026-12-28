# 響查 RingCheck

Android 10+（API 29+）來電自動辨識與防詐騙提醒應用程式，採用原生 **Kotlin + Jetpack Compose（Material 3）** 開發。

## 核心特色

- **僅提示、不攔截**：使用官方 `CallScreeningService`，來電一律正常響鈴由使用者自行決定是否接聽。
- **最不打擾懸浮視窗**：響鈴時於螢幕上方顯示高對比、可上下拖曳的辨識卡片；透過 `TelephonyCallback` / `PhoneStateListener` 偵測接聽或掛斷後立即自動關閉，不彈出通話後干擾視窗。
- **未授權降級通知**：若未授予懸浮視窗權限，自動退回高優先彈出通知（Heads-up Notification），並於通話結束自動撤銷。
- **離線優先＋可擴充線上 API**：
  - 內建台灣官方專線、主要銀行、物流客服與示範詐騙／推銷名單（Room 資料庫），50ms 內即時辨識。
  - 支援台灣區碼、行動／免付費／070 VoIP、境外國碼，以及異常 `+886` 變造／冒用國內官方號碼啟發式警示。
  - 支援 WorkManager 定期同步公開反詐 JSON／CSV 清單（如政府開放資料 165），不覆蓋本機自訂標記。
  - 支援自訂線上查詢 API（URL 範本 `{number}` / `{raw}`、選填 Header、可調逾時），響鈴中並行查詢並原地更新卡片與快取。
- **完整實用工具**：
  - 儀表板一鍵權限與預設來電過濾角色引導
  - 內建「模擬來電測試」面板（可測試詐騙、推銷、`+886` 冒用、境外、未顯示號碼與模擬接聽掛斷）
  - 來電檢測紀錄（支援風險篩選與點擊事後標記）
  - 手動反查、本地名單管理，以及 CSV／JSON 匯入匯出

## 建置與測試

需求：JDK 17+（已於 OpenJDK 21 驗證）、Android SDK API 35。

```bash
# 執行單元測試
./gradlew testDebugUnitTest

# 編譯 Debug APK
./gradlew assembleDebug
```

編譯完成後的 APK 位於 `app/build/outputs/apk/debug/app-debug.apk`。
