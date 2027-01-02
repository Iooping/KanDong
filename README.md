# KanDong 看懂

![KanDong icon](assets/kandong-icon.png)

**KanDong 看懂** — "understand by seeing". An offline Android camera
character scanner for Traditional Chinese, in the style of Pleco's
live OCR: point the camera at a sign, menu, or textbook page and the
meaning appears below in real time.

**Latest: v0.11** (versionCode 11) — series consistency update:
sharp icon corners and styling now match TingDong and XueDong
exactly (styling only, no feature change).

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
- **Offline scanning**: bundled on-device Chinese OCR model and a
  125,674-entry CC-CEDICT dictionary. Sign in once (Google or
  email), then scanning works in airplane mode. Your scans,
  history and saved words stay on your phone — never uploaded.
  Internet is used only for sign-in, account dates, and checking
  for app updates.
- **First-time demo** after sign-in, replayable anytime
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
Gradle (`./gradlew assembleDebug`). Accounts use Firebase Auth +
Firestore via REST; copy
`app/src/main/assets/firebase-config.json.example` to
`firebase-config.json` with your own Firebase project values
(the real config is gitignored and never committed). Note: the
bundled dictionary asset `app/src/main/assets/cedict.tsv.gz` is
CC-CEDICT data (see THIRD_PARTY_NOTICES.md).

There's more ahead. 👀
