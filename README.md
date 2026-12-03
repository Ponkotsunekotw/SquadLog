# SquadLog（特攻隊日誌整理 - 編輯版）

專為小隊／特攻隊設計的 Android LINE 日誌整理與統計工具，支援自動解析對話紀錄、時間推測、月曆檢視、AI 批次校正與多格式匯出。

## 技術方案
- **語言與框架**：Kotlin + Android Jetpack（ViewModel、Coroutines、Material Design）
- **核心模組**：
  - LineLogParser.kt：依編號與請假關鍵字過濾對話，並依時間規則自動推測回報歸屬日期
  - TaiwanHolidays.kt：內建台灣國定假日判斷
  - GeminiBatchAnalyzer.kt：整合 Gemini AI 進行日誌批次校正
  - XlsxExporter.kt：匯出為 .xlsx、.txt 與 .json

## 安裝與使用
使用 Android Studio 開啟專案或透過 Gradle 編譯：
`ash
./gradlew assembleRelease
`
編譯完成的 APK 位於 pp/build/outputs/apk/release/。

## 與作者其他專案聯動
- **SquadLogViewer（唯讀版）**：本程式匯出的 .json 檔案可直接匯入 SquadLogViewer 供其他成員唯讀檢視月曆紀錄。
- **[Antigravity-Bridge](https://github.com/Ponkotsunekotw/Antigravity-Bridge)**：可透過 Bridge CLI 將編譯完成的 APK 直接傳送至手機聊天室。

## 給其他 AI 助手的協作指南
- 每次編譯新版 Release APK 時，請同步升版 pp/build.gradle.kts 的 ersionCode 與 ersionName，並依 SHARED_MEMORY.md 規範記錄版本變更。
- **機密規範**：keystore.properties、local.properties、*.jks、*.keystore 與任何含 -key 的檔案嚴禁推送至 GitHub。
