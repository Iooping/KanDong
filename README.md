# KanDong 看懂

![KanDong icon](assets/kandong-icon.png)

**KanDong 看懂** — "understand by seeing". An offline Android camera
character scanner for Traditional Chinese, in the style of Pleco's
live OCR: point the camera at a sign, menu, or textbook page and the
meaning appears below in real time.

## Features

- **Live camera scan** with a freely adjustable scan box — drag any
  corner or edge to any shape, including a tall column for
  **vertical writing** (auto-detected and read top-to-bottom)
- **Real-time meaning panel**: word, Pinyin, Zhuyin, English meaning,
  an example sentence, and a how-to-use note, updating as you scan
- **Calm mode**: one line at a time, results only change when stable,
  and the selected word stays put until you tap another
- Span-lines toggle, pause, torch, tap-to-focus, still-photo and
  gallery OCR
- Tap any recognized word for its dictionary entry; listen with
  on-device text-to-speech; save words and review scan history
- **Fully offline**: bundled on-device Chinese OCR model and a
  125,674-entry CC-CEDICT dictionary. No internet permission —
  the only permission is the camera. Works in airplane mode.
- Minimalist geometric design, dark mode

KanDong pairs with TingDong 聽懂 (understand by listening) and
XueDong 學懂 (learn & understand).

## Download

Free prototype APK (debug-signed; Android may ask you to allow
installing from your browser) from
[GitHub Releases](https://github.com/Iooping/KanDong/releases).

## Build

Kotlin + Jetpack Compose, CameraX, ML Kit Text Recognition
(Chinese, bundled model). Open in Android Studio or build with
Gradle (`./gradlew assembleDebug`). Note: the bundled dictionary
asset `app/src/main/assets/cedict.tsv.gz` is CC-CEDICT data
(see THIRD_PARTY_NOTICES.md).

There's more ahead. 👀
