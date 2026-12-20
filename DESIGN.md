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

系統 sans。標題 16sp semibold，時間 12sp，啟動頁標題 28sp。

## Layout

依**視窗尺寸**切結構，不依機型。Material 寬度：Compact <600 / Medium 600–839 / Expanded ≥840。高度 Compact <480。

- 空狀態：安全區內啟動頁。窄窗單欄；平板或手機橫向為雙欄（播放來源 | 最近播放或首次使用的手勢提示）。大螢幕主按鈕最大寬 520dp，不橫拉滿版
- 播放中：影片滿版；音樂封面窄窗 220dp、平板 280dp、矮窗 136dp。控制層蓋在畫面上
- 清單：寬度或高度 Compact → 底部工作表（矮窗限高約 72%）；其餘右側欄（中寬 320dp、展開 360dp）。平板選曲後側欄保持開啟
- 設定：窄窗／矮窗底部工作表；平板工作區為置中對話框
- 全螢幕：橫向 + 隱藏系統列，同一套覆蓋控制
- 子母畫面：只留影片，系統小窗自帶上一首／播放／下一首
- 背景：媒體通知顯示標題與封面，控制與播放器同一套清單
- 分割畫面給手機寬度時走手機結構，不因是平板就出側欄

## Elevation & Depth

控制層用上下黑色漸層，不用卡片陰影。HUD 用 `#D9000000` 圓角塊。封面 16dp 陰影。

## Shapes

播放鈕正圓。首頁清單列與次要按鈕 16dp，主按鈕 22dp。進度條圓角細線。

## Components

### Overlay chrome
點一下切換。播放中自動隱藏。暫停時保持。鎖定時只留解鎖鈕。

### Gestures
單擊顯示／隱藏；雙擊左右 ±10 秒；雙擊中央播放；左右滑進度；左垂直亮度；右垂直音量；長按 2×。

### Playlist sheet
清單／最近／串流。手機與矮窗用底部工作表；平板工作區用右側欄，選曲後保持開啟。不要在手機上常駐側欄。

## Do's and Don'ts

### Do:
- **Do** 讓畫面自己播，控制層退到後面。
- **Do** 用和主流手機播放器相同的手勢。

### Don't:
- **Don't** 把停止、音量拉條、±10 秒、狀態列放回主畫面。
- **Don't** 讓單擊左右直接跳轉（那會跟顯示控制打架）。
