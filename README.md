# 血糖小日記 🩸

記錄血糖與餐點的個人小工具，兩個版本：

## 📱 Android 版（`android-app/`）

- 純原生 Kotlin + Jetpack Compose，**完全離線**：所有資料與照片只存在手機裡，不需要任何伺服器。
- 功能：
  - 四時段記錄：🌤️ 起床空腹 → 🌅 早餐 → ☀️ 中餐 → 🌙 晚餐
  - 餐點照片（最多 10 張，自動壓縮）
  - 本週報表：週切換、補登、編輯、刪除、照片放大、每時段統計
  - 餐後 1／2 小時系統通知提醒
- **下載 APK**：每次 push 到 `main`（且更動 `android-app/**`）會自動編譯，到 [Actions](../../actions) 頁最綠的那次 run 下方 **Artifacts** 下載 `glucose-debug-apk`，傳到手機安裝即可（需允許安裝未知來源App）。

## 🌐 Web 版（`glucose/`）

PHP 版，資料存在 `private/glucose/`（已在 `.gitignore`，永不進版控）。餐後血糖可分別記錄餐後 1 小時與 2 小時（同一餐兩欄各填其一或兩者皆填；空腹為單一數值），舊資料自動歸類為餐後 1 小時。本機跑法範例：

```bash
php -S localhost:8080 -t glucose
```

> 實際部署時把 `glucose/` 放網站根目錄、`private/` 放同層即可，程式會自動找 `../private/glucose`。

## 免責

本工具僅供個人記錄參考，不構成任何醫療建議。數值異常請回診與醫師討論。
