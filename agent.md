# FengBroPlayerMobile

GitHub 儲存庫為 https://github.com/huang1988pioneer/FengBroPlayerMobile ，遠端名稱為 `origin`。

## 自動提交與推送

- 完成每次修改後，先檢查差異並執行相關測試。Android 程式碼變更請執行 `bash gradlew :core:test :app:assembleDebug`。
- 驗證通過後，自動將本次任務相關檔案加入暫存區，檢查 `git diff --cached --check`，再以簡短明確的訊息執行 `git commit`。
- 保留其他未提交的工作。不要提交 APK、金鑰、local.properties 或本機 SDK。
- 提交成功後，自動執行 `git push origin HEAD`，將目前分支推送至 GitHub 同名分支。推送遭拒時，保留本機提交並回報原因，不強制推送。
- 推送後核對遠端分支與本機 HEAD 的提交雜湊，回報驗證結果與推送狀態。

## App 圖示

每次發行 APK 都要保留鋒兄播放器專屬的 Android 啟動圖示。一般與圓形圖示共用薄荷綠唱片及播放符號，並在建置後確認 APK 內含兩種圖示資源。
