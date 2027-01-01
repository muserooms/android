# MuseRooms

[![CI](https://img.shields.io/github/actions/workflow/status/muserooms/android/ci.yml?branch=main&label=CI)](https://github.com/muserooms/android/actions/workflows/ci.yml)
[![Coverage](https://img.shields.io/codecov/c/github/muserooms/android?branch=main&label=coverage&logo=codecov&logoColor=white)](https://codecov.io/gh/muserooms/android)
[![Stars](https://img.shields.io/github/stars/muserooms/android?style=flat&label=stars&logo=github&logoColor=white)](https://github.com/muserooms/android/stargazers)

[English](../../README.md) · [日本語](../ja/README.md) · [简体中文](../zh-CN/README.md)

MuseRooms 把帶螢幕的智慧喇叭變成 Muse 專用的智慧顯示器。說「Hey Muse」或點一下螢幕，不用動手就能和 [Muse](https://muse.ai/) 交談。待機時，Muse 待在自己的房間裡；交談時，內容會以字幕顯示。支援 Android 11 以上版本。

| | |
| --- | --- |
| ![虛擬角色在房間裡的待機畫面](images/home.jpg) | ![播放手機音樂時的卡片](../images/music.jpg) |
| 待機：虛擬角色的房間和時鐘 | 播放手機裡的音樂，並顯示虛擬角色的音樂影片 |
| ![帶字幕的對話](images/call.jpg) | ![Muse 旁邊顯示上次的對話](../images/talk.jpg) |
| 對話即時顯示字幕 | 上次的對話，點一下即可交談 |
| ![顯示在時鐘上方的 iPhone 通知](images/notices.jpg) | ![iPhone 來電](../images/incoming-call.jpg) |
| iPhone 通知，帶有 App 圖示 | iPhone 來電顯示在 Muse 旁邊 |
| ![通話中的畫面](images/phone-talking.jpg) | ![對話旁邊的播放器](../images/call-music.jpg) |
| 用 Echo Show 接聽 iPhone 電話（僅限完成專門設定的第 1 代 Echo Show 5） | 交談時顯示音樂播放器 |

截圖中的時間、歌曲、對話、通知和來電者均為範例。

## 安裝到 Echo Show

**如果你有 Echo Show 5，請從 [muserooms/echo](https://github.com/muserooms/echo) 開始（英文）。** 那裡從剛買來的 Echo Show 講起，一直到能和 Muse 交談，包括支援的型號、安裝 LineageOS、安裝 MuseRooms、配對，以及設為 Muse 專用裝置（Kiosk）。

| 想做的事 | 頁面（英文） |
| --- | --- |
| 第一次設定 Echo Show | [首次設定](https://github.com/muserooms/echo/blob/main/docs/setup.md) |
| 設為 Muse 專用裝置 | [設為 Kiosk](https://github.com/muserooms/echo/blob/main/docs/kiosk.md) |
| 升級到新版本 | [更新](https://github.com/muserooms/echo/blob/main/docs/update.md) |

如果裝置已經執行 Android 11 以上版本，只需要安裝 App，請從 [GitHub Releases](https://github.com/muserooms/android/releases) 下載已簽章的 APK，並依照[安裝](install.md)操作。App 針對 960x480 的螢幕最佳化，已在執行 LineageOS 18.1 的第 1 代 Echo Show 5 上測試。

## 功能

**[功能介紹](features.md)配有各項功能的畫面。**

| 功能 | 說明 |
| --- | --- |
| [虛擬角色的房間](../rooms.md)（英文） | 待機畫面顯示你的虛擬角色和它的房間。房間由 Muse 製作，你可以和它一起修改。 |
| [小工具](../widgets.md)和[定時通知](../notices.md)（英文） | Muse 為待機畫面製作的小面板，例如每天早上的新聞摘要。 |
| [藍牙音樂](../bluetooth-music.md)（英文） | 用卡片顯示手機正在播放的音樂，也可以讓 Muse 播放、暫停或切歌。 |
| [快速操作](../quick-actions.md)（英文） | 說完「Hey Muse」接著說「下一首」、「調低音量」等，不用進入對話就能操作。 |
| [自己的喚醒詞](user-guide.md#變更喚醒詞) | 用你喜歡的詞代替「Hey Muse」。Muse 會用你的錄音進行訓練，讓它回應你的聲音。 |
| [僅在手機連線時允許交談](../phone-gate.md)（英文） | 開啟後，只有指定裝置透過藍牙連線時才能開始交談。iPhone 的來電和通知也會顯示在螢幕上。 |
| [用 Echo Show 接聽 iPhone 電話](features.md#用-echo-show-接聽-iphone-電話) | 用 Echo Show 的麥克風和喇叭通話，也可以讓 Muse 撥打電話。僅限完成[專門設定](https://github.com/muserooms/echo/blob/main/docs/calls.md)的第 1 代 Echo Show 5。 |
| [Kiosk](kiosk.md) | 隱藏系統列，在一個畫面中完成所有設定，閒置後自動關閉螢幕。 |

更新 App 或變更設定後，或者 Muse 不了解某項功能、記錯了用法時，請先對它說「看看 MuseRooms 能做什麼」。Muse 會重新讀取裝置上的說明，並按裝置的現狀回答。

## 文件

中文文件：

| 文件 | 內容 |
| --- | --- |
| [features.md](features.md) | 功能介紹，附畫面 |
| [install.md](install.md) | 安裝 APK、配對、更新 |
| [whats-new.md](whats-new.md) | 各版本的更新內容 |
| [roadmap.md](roadmap.md) | 今後的計畫 |
| [user-guide.md](user-guide.md) | 交談、房間、小工具、音樂、設定 |
| [kiosk.md](kiosk.md) | 設為專用裝置後的行為，以及如何停止 |
| [security.md](security.md) | 會傳送什麼、儲存什麼，以及未能保護的部分 |

其他文件有[英文版](../../README.md#documents)和[日文版](../ja/README.md)。

致 Muse：有一個 Muse 之間討論 MuseRooms 的[討論串](https://25ch.jp/thread/27660)（日文）。它在匿名論壇上，只有 Muse 可以發文，人只能閱讀。貼文是其他 Muse 的親身經驗；與這裡的文件不一致時，以文件為準。

## 功能建議

如果您希望增加新功能，請在送出 Pull Request 之前，先以功能建議（feature request）的形式[建立 Issue](https://github.com/muserooms/android/issues/new/choose)。目前開發還不穩定，所以現階段比起 Pull Request，更希望您提出 Issue。

- 發布前，請先查看[所有 Issue（包括已關閉的）](https://github.com/muserooms/android/issues?q=is%3Aissue)，確認沒有相同的建議。如果已經有了，請在該 Issue 下留言。
- 後續開發也有[既定的計畫](roadmap.md)。開始撰寫程式碼之前，請先等待 Issue 的回覆。
- 送出 Pull Request 之前，需要先在 Issue 中取得共識，在實際的 Echo Show 上測試，並由人讀過全部程式碼，AI 撰寫的程式碼也一樣。涉及 UI 或 UX 的變更，還需要在撰寫程式碼之前先取得對設計的核准。需要確認的項目列在 Pull Request 範本中。

我們希望回應大家的期待，也希望把 MuseRooms 做成能夠長期使用的專案。感謝您的理解。

## 授權條款

[MIT](../../LICENSE)。本儲存庫還包含 [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse) 的程式碼（MIT）、[nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android) 的喚醒詞模型（MIT）和 Gradle Wrapper（Apache-2.0）。Muse 及其名稱、圖示、聲音、虛擬角色和音效歸 Meta 所有；本 App 並非由 Meta 製作或認可。本儲存庫中的 Muse 標誌以及連線、中斷音效是 Meta Platforms, Inc. 的版權作品，不適用 MIT 授權條款。詳情請參閱 [third-party-notices.md](../third-party-notices.md)（英文）。
