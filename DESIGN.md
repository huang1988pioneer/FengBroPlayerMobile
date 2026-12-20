---
name: 鋒兄播放器
description: Android 滿版播放器，Pro Dark + 手機播放器手勢
colors:
  accent: "#69E5CB"
  accent-soft: "#37BFA9"
  accent-glow: "#A0F6E5"
  bg-app: "#0A1019"
  bg-stage: "#000000"
  bg-panel: "#101B28"
  bg-card: "#172332"
  text-primary: "#F4F8FC"
  text-secondary: "#B8C8D8"
  text-muted: "#93A8BC"
typography:
  title:
    fontFamily: "sans-serif"
    fontSize: "16sp"
    fontWeight: 600
  body:
    fontFamily: "sans-serif"
    fontSize: "13sp"
    fontWeight: 400
  time:
    fontFamily: "sans-serif"
    fontSize: "12sp"
    fontWeight: 500
rounded:
  control: "999px"
  sheet: "14px"
  cover: "16px"
spacing:
  touch: "48dp"
  overlay-pad: "12dp"
components:
  overlay-play:
    backgroundColor: "#99000000"
    textColor: "#FFFFFF"
    rounded: "{rounded.control}"
    size: "76dp"
  scrub-active:
    backgroundColor: "{colors.accent}"
    height: "3dp"
---

# Design System: 鋒兄播放器

## Overview

**Creative North Star: "The phone player you already know"**

播放中畫面是唯一主角。控制層是半透明覆蓋，不是桌面工具列。手勢對齊 YouTube、Bilibili、MX Player、nPlayer、VLC for Android。

**Key Characteristics:**
- 深藍介面、純黑影片底色，薄荷綠標示主要操作與播放狀態
- 控制層點一下出現、播放中約 3 秒消失
- 48dp 觸控目標

## Colors

單一強調色 `#69E5CB`，用於進度、選取項目、操作圖示與主按鈕。

薄荷綠按鈕搭配深色文字與圖示。暫停時顯示薄荷綠播放鈕，播放時切換為半透明黑底白色暫停鈕。

## Typography

系統 sans。標題 16sp semibold，時間 12sp，開場標題 30sp，媒體庫標題 23sp。

## Layout

依**視窗尺寸**切結構，不依機型。Material 寬度：Compact <600 / Medium 600–839 / Expanded ≥840。高度 Compact <480。

- 開場：首次開啟時置中顯示薄荷綠唱片、「鋒兄影音播放器」與「威力彩頭獎得主鋒兄 製作」約 1.65 秒。只讓外圈波紋移動，從背景切回時直接恢復原畫面。
- 媒體庫：淺藍漸層至白底，藍色標示選取狀態。底部分為本機、音樂、傳輸、我的。可切換清單與自適應網格。
- 播放中：影片滿版，控制層覆蓋在影片上。音樂頁顯示旋轉唱片與唱臂，橫向時唱片與控制分列左右，收合後在媒體庫底部顯示迷你播放器。
- 清單：寬度或高度 Compact → 底部工作表（矮窗限高約 72%）；其餘右側欄（中寬 320dp、展開 360dp）。平板選曲後側欄保持開啟
- 設定：直向手機使用底部工作表，橫向手機與平板使用右側面板。
- 全螢幕預設橫向並隱藏系統列。旋轉鍵可獨立切換直向或橫向，畫面設定可改為跟隨系統。退出全螢幕恢復系統方向。
- 子母畫面：只留影片，系統小窗自帶上一首／播放／下一首
- 背景：媒體通知顯示標題與封面，控制與播放器同一套清單
- 分割畫面給手機寬度時走手機結構，不因是平板就出側欄

## Elevation & Depth

控制層用上下黑色漸層，不用卡片陰影。HUD 用 `#D9000000` 圓角塊。封面 16dp 陰影。

## Shapes

播放鈕正圓。資料夾列 14dp 圓角，迷你播放器使用膠囊形。進度條圓角細線。

## Components

### Overlay chrome
點一下切換。影片播放中自動隱藏。暫停時保持。鎖定時只留解鎖鈕。

### Gestures
單擊顯示或隱藏控制，雙擊左右跳轉 10 秒，雙擊中央播放或暫停，長按 2×。影片的「更多」選單提供手勢說明。

- 橫向滑動時在中央顯示方向、實際時間差、目標時間與進度。以起滑時的播放位置為基準，整個畫面寬度對應最多 120 秒，放開才跳轉，取消時恢復原進度。
- 垂直滑動以起點決定調整項目。左半側用暖黃色直條呈現播放器亮度，右半側用薄荷綠直條呈現播放器音量。上滑增加，下滑減少。滑過中線仍維持原項目。
- 雙指以指尖中點為中心縮放影片，最大 4 倍。僅變換影片表面，字幕與控制維持原始大小。放大時以拖曳移動畫面，單指滑動調整進度、亮度及音量的功能在還原至 1 倍後恢復。
- 畫面移動範圍依影像實際尺寸限制，避免拖出新的黑邊。旋轉時保留倍率及相對位置，切換影片時回到原始大小。
- 鎖定控制時固定螢幕方向。鎖定控制與子母畫面中停用手勢。返回媒體庫時由系統管理亮度與方向。

### 影片續播

影片清單在縮圖下緣顯示薄荷綠進度條，片名下方標示上次播放時間。手動開啟有進度的影片時，置中顯示片名、時間和兩個選項。「繼續播放」使用薄荷綠底配深色文字，「從頭播放」為次要按鈕。關閉視窗保留進度，選定後才開始播放並切換螢幕方向。

### Playlist sheet
清單／最近／串流。手機與矮窗用底部工作表；平板工作區用右側欄，選曲後保持開啟。不要在手機上常駐側欄。

## Do's and Don'ts

### Do:
- **Do** 讓畫面自己播，控制層退到後面。
- **Do** 用和主流手機播放器相同的手勢。

### Don't:
- **Don't** 把停止、音量拉條、±10 秒、狀態列放回主畫面。
- **Don't** 讓單擊左右直接跳轉（那會跟顯示控制打架）。
