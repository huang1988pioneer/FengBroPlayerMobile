# 鋒兄播放器（FengBroPlayerMobile）

Android 版多媒體播放器，移植自 [MusicVideoMediaPlayer](https://github.com/huang1988pioneer/MusicVideoMediaPlayer) 的 **Stage-centric Pro Player** 架構（參考 KMPlayer / PotPlayer IA）。

桌面原作為 AvaloniaUI + LibVLC；本專案改為 **Kotlin + Jetpack Compose + Media3**，以淺色媒體庫瀏覽檔案，播放時切換為深色介面。

## App 截圖

| 品牌開場 | 本機資料夾 | 音樂與迷你播放器 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/intro.png" width="250" alt="鋒兄影音播放器開場"> | <img src="docs/screenshots/home.png" width="250" alt="本機資料夾與快捷操作"> | <img src="docs/screenshots/mini.png" width="250" alt="曲目清單下方的迷你播放器"> |

| 唱片播放器 | 應用程式圖示 |
|:---:|:---:|
| <img src="docs/screenshots/music.png" width="250" alt="音樂播放、歌詞、循環與佇列"> | <img src="docs/screenshots/launcher.png" width="250" alt="鋒兄播放器的薄荷綠唱片圖示"> |

| 橫向影片 | 更多選單 |
|:---:|:---:|
| <img src="docs/screenshots/playback.png" width="420" alt="橫向播放本機影片"> | <img src="docs/screenshots/options.png" width="420" alt="影片播放右側快捷選單"> |

[下載 Android 正式版 APK](https://github.com/huang1988pioneer/FengBroPlayerMobile/releases/latest)（Android 8.0 以上）

## 介面架構

| 區域 | 內容 |
|------|------|
| **本機** | 瀏覽資料夾或全部影片。可搜尋、切換清單與網格，依名稱、修改時間、長度或大小排序 |
| **音樂** | 依曲目、播放清單、專輯、演出者或資料夾選曲。收合播放器後仍可播放 |
| **傳輸** | 輸入串流網址、查看串流紀錄，或使用 Android 分享選單傳送檔案 |
| **我的** | 最近播放、我的收藏、播放清單 |
| **主舞台** | 從媒體庫選取橫向影片會進入全螢幕。音樂頁提供唱片動畫、A–B 循環、歌詞與播放佇列 |
| **播放清單** | 手機由底部滑出；平板為右側面板。分頁：清單 / 最近 / 串流 |
| **控制層** | 影片上方可切換螢幕方向、畫面比例、音軌、字幕、倍速與更多功能，下方控制進度、上一首、播放／暫停、下一首及全螢幕 |
| **更多** | 播放清單、畫面設定、音軌、字幕、手勢操作、鎖定、子母畫面、資訊、收藏、分享、播放診斷與速度設定 |

點「瀏覽手機影片」或「瀏覽手機音樂」才會要求對應的媒體讀取權限。也可以直接選取單一檔案或資料夾。從媒體庫選曲會優先播放目前清單，原有佇列仍保留。

在音樂頁按一次 A–B 設定起點，再按一次設定終點，第三次取消。載入 LRC 歌詞後可點選某一行跳轉。

### 開啟媒體

| 方式 | 說明 |
|------|------|
| 選單 / 控制列「開啟檔案」 | 音樂 + 影片（SAF，權限可持久化） |
| 開啟資料夾 | 遞迴掃描音訊／影片，並配對同名字幕 |
| 同名字幕 | 開影片時自動載入同名 `.srt`（同資料夾；也可一次選影片+字幕） |
| 同名歌詞 | 開音樂／影片時自動載入同名 `.lrc` |
| 開啟網路串流 | http(s) 直連、HLS / DASH；YouTube / Bilibili 等網頁以 NewPipe Extractor 解析 |
| 系統分享 / 開啟方式 | 可從其他 App 丟入檔案或 URL |

本機與直連串流由 **Media3 ExoPlayer** 播放。清除清單會清空佇列並停止播放。

## 影片播放進度記憶

再次開啟未看完的影片時，播放器會顯示上次播放時間、總片長和進度條。選擇前不會開始播放。

| 影片清單 | 再次開啟影片 |
|:---:|:---:|
| <img src="docs/screenshots/video-progress.png" width="260" alt="影片清單標示上次播放位置"> | <img src="docs/screenshots/resume.png" width="260" alt="繼續播放或從頭播放的選擇視窗"> |

- **繼續播放**　從上次離開的位置接著看。
- **從頭播放**　清除舊進度，從片頭重新開始。
- **關閉或返回**　取消開啟，保留上次進度。要刪除單一紀錄，可在影片清單點「⋮ → 清除播放進度」。

進度保存在裝置上，最多保留 300 筆。播放中約每 3 秒更新，暫停、跳轉和切換影片時也會記錄。刪除最近播放紀錄會一併清除對應的進度。

開頭未滿 1 秒、已播完或只剩最後 1 秒的影片，重開時會從頭播放。短於 20 秒的影片以最後 5% 為片尾。音樂、直播及無法跳轉的媒體不記錄進度。

自動接播或透過通知欄、鎖定畫面、耳機及子母畫面切換影片時，會直接從已記錄的位置繼續，無須開啟 App 確認。

## 影片縮放與螢幕旋轉

| 雙指放大後可點「還原大小」 | 更多 → 畫面設定 |
|:---:|:---:|
| <img src="docs/screenshots/zoom.png" width="420" alt="影片放大至 200% 後顯示還原大小按鈕"> | <img src="docs/screenshots/display.png" width="420" alt="選擇跟隨系統、直向、橫向及影片縮放倍率"> |

- **雙指縮放**　兩指在影片上張開可放大，捏合可縮小，範圍為 1 至 4 倍。也可在「更多 → 畫面設定」選擇預設倍率。
- **拖曳移動**　放大後，用單指拖曳查看超出螢幕的部分。捏合至 100%，或點畫面叫出控制列再點「還原大小」，即可恢復單指快轉、倒轉、亮度和音量手勢。
- **旋轉螢幕**　點右上方的旋轉鍵切換直向與橫向，全螢幕中也可使用。若要依手機設定旋轉，請到「更多 → 畫面設定」選擇「跟隨系統」。
- 旋轉時保留縮放倍率與播放進度。切換影片或更改填滿模式會重設縮放。鎖定控制期間也會鎖定螢幕方向。

## 手勢與快捷行為

播放影片時，點右上角的「⋮」再選「手勢操作」即可查看說明。橫向、直向皆可使用。影片在原始倍率時，從播放畫面空白處起滑，起滑方向和位置會決定這次手勢。

| 向右快轉 | 向左倒轉 |
|:---:|:---:|
| <img src="docs/screenshots/seek-forward.png" width="420" alt="預覽快轉一分鐘後的播放時間"> | <img src="docs/screenshots/seek-backward.png" width="420" alt="預覽倒轉三十秒後的播放時間"> |
| **左側調亮度** | **右側調音量** |
| <img src="docs/screenshots/brightness.png" width="420" alt="左側亮度與百分比"> | <img src="docs/screenshots/volume.png" width="420" alt="右側播放器音量與百分比"> |

<details>
<summary>查看播放器內的手勢說明</summary>

<img src="docs/screenshots/gesture-guide.png" width="640" alt="手勢操作選單">

</details>

| 操作 | 功能 |
|------|------|
| 點一下畫面 | 顯示／隱藏控制（影片播放中約 3 秒自動隱藏） |
| 雙擊左側／右側 | 倒退／快轉 10 秒，連點可累加 |
| 雙擊中央 | 播放／暫停 |
| 向左／向右滑 | 倒轉／快轉。顯示時間差和目標時間，放開時跳轉。滑滿一個螢幕最多移動 2 分鐘，短片依片長換算。可拖曳底部進度條跳到任意位置 |
| 左半邊上下滑 | 上滑調亮，下滑調暗。離開播放器後恢復系統亮度 |
| 右半邊上下滑 | 上滑提高播放器音量，下滑降低，滑到 0% 靜音。手機媒體音量仍由實體音量鍵控制 |
| 長按 | 二倍速，放開恢復 |
| 鎖定 | 停用播放手勢並隱藏控制，只留解鎖鈕 |
| 子母畫面 | 影片可縮小到系統小窗；按 Home 也會自動進入（Android 12+） |
| 返回鍵 | 先關清單／設定或解鎖，再退出全螢幕 |
| 通知／鎖定畫面 | 播放時按主畫面鍵切到背景，下拉通知欄即可暫停、繼續或切換上一首與下一首 |

## 設計語言

- **Pro Dark**：中性深灰 `#0D0D0D`–`#1E1E1E`
- 強調色鎖定 **`#3B9EFF`**
- 舞台滿版 + 覆蓋式控制層（點一下顯示／隱藏）
- 中文（zh-TW）介面；預設音量 100%

## 專案結構

```
FengBroPlayerMobile/
├── core/     # 純 JVM：模型、播放清單語意、LRC、最近播放、串流 URI
├── app/      # Android：Compose UI、Media3、SAF、NewPipe 解析
└── docs 對應來源：MusicVideoMediaPlayer 的 stage-centric 設計
```

桌面版行為對照（刻意保留）：

- `Playlist` 為唯一佇列；next / prev / 播畢自動跳過不可播放列
- 混合匯入只自動播放**第一個新加入且可播放**的項目
- 最近播放 50 筆、網路串流 30 筆，Room 持久化
- 進入全螢幕會暫藏清單，離開後還原

## 與桌面版的差異

| 項目 | 桌面（Avalonia） | Android（本專案） |
|------|------------------|-------------------|
| UI | Avalonia XAML | Jetpack Compose |
| 引擎 | LibVLC | Media3 ExoPlayer（HLS / DASH / RTSP） |
| 影片手勢 | HWND 限制，鍵盤為主 | 左右滑跳轉、左側調整亮度、右側調整音量 |
| 檔案 | 原生路徑 + 拖放 | Storage Access Framework |
| YouTube | 系統 yt-dlp | NewPipe Extractor |
| 背景播放 | 視窗內 | MediaSession 前景服務 + 媒體通知／鎖定畫面 |
| 子母畫面 | 無 | 系統 PiP，播放中按 Home 或畫面上的子母畫面鈕 |

部分容器（舊 AVI / 特殊 MKV）受 Android 解碼器限制，與桌面 LibVLC 的格式覆蓋範圍不完全相同。

## 下載

正式 APK 見 [Releases](https://github.com/huang1988pioneer/FengBroPlayerMobile/releases)。打 `v*` 標籤會由 GitHub Actions 自動建置並上傳。

## 建置

需求：

- JDK 17+
- Android SDK（compileSdk 35）
- Android Studio 或命令列 Gradle

```bash
# Windows
.\gradlew.bat :core:test
.\gradlew.bat :app:assembleRelease
```

產出 APK：`app/build/outputs/apk/release/app-release.apk`

第一次建置會下載 Gradle 與 Android 依賴，需網路。

## 來源

移植參考：<https://github.com/huang1988pioneer/MusicVideoMediaPlayer>

## 本機播放與診斷

在影片右上角或音樂進度條上方點選「更多」，再選「播放診斷」。可查看播放位置、緩衝、音訊格式、解碼器、焦點相關事件與最近 100 筆播放事件。複製或匯出報告時會省略檔名、路徑和原始例外訊息。播放啟動後若持續停在 0:00，提示視窗可直接重試、重新選檔或查看診斷。

### 音樂與背景播放

- 按返回鍵會先關閉面板。在音樂播放頁再按返回鍵，音樂繼續播放，底部的迷你播放器會顯示曲名、時間和進度環。
- 點封面或曲名可展開播放器。也可以直接暫停、繼續、切歌或查看佇列。窄螢幕會優先保留播放時間和下一首按鈕。
- 在首頁再按返回鍵或切換到其他 App，仍可從通知欄控制播放。點通知的曲名區會回到目前曲目，保留播放位置。暫停時拖曳系統進度條，迷你播放器也會更新。
- 要結束播放，請在播放器選單選擇「停止播放並關閉背景服務」。移除通知不會停止播放。

影片全螢幕播放時，返回鍵會退出全螢幕。在影片頁點左上角箭頭會停止影片並回到原清單。

測試本機音訊可使用 `ANDROID_SERIAL=<裝置> bash scripts/check-local-audio.sh content://media/external/audio/media/<編號>`，請先在測試裝置上允許通知，並使用長於 60 秒的音訊 URI。腳本會核對完整播放頁、迷你播放器和背景的 MediaSession 播放位置，並檢查媒體通知。
