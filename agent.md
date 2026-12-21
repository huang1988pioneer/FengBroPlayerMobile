# FengBroPlayerMobile

GitHub 儲存庫為 https://github.com/huang1988pioneer/FengBroPlayerMobile ，遠端名稱為 `origin`。

## 自動編譯、提交與推送

- 每次新建自動 Release（包含重新發行）在建置前先執行 `python3 scripts/prepare-release.py`，自動將 versionName 末段和 versionCode 各加一，並將 app/build.gradle.kts 納入同次提交。核對兩者都高於上一次公開版本，並確認 APK 內版本一致才發布。已提交的同一次發行若只重試推送或上傳，沿用該提交的版本。
- 每次完成修改後，自動檢查差異並執行 `bash gradlew :core:test :app:assembleDebug :app:assembleRelease`，產生 Release APK。測試或編譯失敗時先修復並重新驗證，未通過不得發布。
- 驗證通過後，自動將本次任務相關檔案加入暫存區，檢查 `git diff --cached --check`，再以簡短明確的訊息執行 `git commit`。
- 保留其他未提交的工作。不要提交 APK、金鑰、local.properties 或本機 SDK。
- 提交成功後，自動執行 `git push origin HEAD`，將目前分支推送至 GitHub 同名分支。推送遭拒時，保留本機提交並回報原因，不強制推送。
- 推送後核對遠端分支與本機 HEAD 的提交雜湊，回報驗證結果與推送狀態。

## 自動上傳至 GitHub Releases

- 每次修改完成並確認推送成功後，自動將本次建置的 `app/build/outputs/apk/release/app-release.apk` 上傳至 GitHub Releases，無須另行提醒。
- 上傳前使用 `apksigner verify` 驗證簽章，確認版本與下方圖示要求。將 APK 命名為 `FengBroPlayerMobile-<版本>-<提交短雜湊>.apk`。
- 使用 `android-<版本>-<提交短雜湊>` 作為標籤，避免觸發既有的 `v*` 發行流程。透過 `gh release create` 指定 `--target` 為本次完整提交雜湊，附上 APK 與繁體中文更新摘要。
- 重試時核對既有標籤指向相同提交，再用 `gh release upload` 補上缺少的 APK。保留歷史版本，不覆寫同名但內容不同的檔案。
- 比對 GitHub 資產與本機 APK 的 SHA-256，確認發行頁已公開且附件可下載。回報版本、提交雜湊、測試結果、發行頁與 APK 直接下載連結。發布失敗時保留本機 APK 並說明原因。

## App 圖示

每次發行 APK 都要保留鋒兄播放器專屬的 Android 啟動圖示。一般與圓形圖示共用薄荷綠唱片及播放符號，並在建置後確認 APK 內含兩種圖示資源。
