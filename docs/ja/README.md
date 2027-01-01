# MuseRooms

[![CI](https://img.shields.io/github/actions/workflow/status/muserooms/android/ci.yml?branch=main&label=CI)](https://github.com/muserooms/android/actions/workflows/ci.yml)
[![Coverage](https://img.shields.io/codecov/c/github/muserooms/android?branch=main&label=coverage&logo=codecov&logoColor=white)](https://codecov.io/gh/muserooms/android)
[![Stars](https://img.shields.io/github/stars/muserooms/android?style=flat&label=stars&logo=github&logoColor=white)](https://github.com/muserooms/android/stargazers)

[English](../../README.md) · [简体中文](../zh-CN/README.md) · [繁體中文](../zh-TW/README.md)

MuseRoomsは、画面付きのスマートスピーカーをMuseのスマートディスプレイにするアプリです。「Hey Muse」と言うか画面をタップすると、手を使わずに[Muse](https://muse.ai/)と話せます。待機画面ではMuseが部屋の中にいて、会話は字幕で表示されます。Android 11以上で動きます。

| | |
| --- | --- |
| ![アバターの部屋が流れる待機画面](images/home.jpg) | ![スマートフォンの音楽の再生カード](images/music.jpg) |
| 待機画面。アバターの部屋と時計 | スマートフォンの音楽を流している画面。アバターは音楽用の動画になります |
| ![字幕が出ている会話の画面](images/call.jpg) | ![Museの横に出る前回の会話](images/talk.jpg) |
| 会話の画面。話した内容が字幕で出ます | 前回の会話。タップすると話せます |
| ![時計の場所に出るiPhoneの通知](images/notices.jpg) | ![iPhoneへの着信](images/incoming-call.jpg) |
| iPhoneの通知。アプリのアイコン付きで出ます | iPhoneへの着信。Museの横に出ます |
| ![通話中の画面](images/phone-talking.jpg) | ![会話の横に出したプレイヤー](images/call-music.jpg) |
| iPhoneの電話での通話（Echo Show 5の第1世代。専用の設定が必要） | 会話中に出した音楽プレイヤー |

画面の時刻、曲、会話の内容、通知、着信の相手は見本です。

## Echo Showに入れる

**Echo Show 5をお持ちなら、[muserooms/echo](https://github.com/muserooms/echo/blob/main/docs/ja/README.md)から始めてください。** 買ってきたままのEcho Showで、Museと話せるようになるまでを順番に説明しています。使える機種、LineageOSの入れ方、MuseRoomsの入れ方、ペアリング、Muse専用の機械（キオスク）にする方法があります。

| したいこと | ページ |
| --- | --- |
| Echo Showをはじめて設定する | [はじめて設定する](https://github.com/muserooms/echo/blob/main/docs/ja/setup.md) |
| Muse専用の機械にする | [キオスクにする](https://github.com/muserooms/echo/blob/main/docs/ja/kiosk.md) |
| 新しいバージョンにする | [アップデートする](https://github.com/muserooms/echo/blob/main/docs/ja/update.md) |

Android 11以降がもう動いていて、アプリだけを入れたいときは、[GitHub Releases](https://github.com/muserooms/android/releases)の署名済みのAPKを使い、[install.md](install.md)の手順で入れてください。今いちばん調整しているのは、960×480の画面です。LineageOS 18.1を入れた、Echo Show 5の第1世代で確かめています。

## できること

**画面付きの紹介は[できること](features.md)にあります。**

| 機能 | 内容 |
| --- | --- |
| [アバターの部屋](rooms.md) | 待機画面に、あなたのアバターがいる部屋を表示します。部屋はMuseと一緒に作って変えます。 |
| [ウィジェット](widgets.md)と[お知らせ](notices.md) | Museが作り、待機画面に表示する小さなパネルです。毎朝のニュースのまとめなどにも使えます。 |
| [Bluetoothで流す音楽](bluetooth-music.md) | スマートフォンの音楽を、再生カードに表示します。Museから再生、一時停止、曲送りができます。 |
| [クイックアクション](quick-actions.md) | 「Hey Muse」のあとに「次の曲」「音量下げて」のような短い言葉を言うと、会話を開かずに操作します。 |
| [自分専用のウェイクワード](user-guide.md#ウェイクワードを変える) | 「Hey Muse」の代わりに、好きな言葉で話しかけられます。録音した声からMuseが学習し、あなたの声に反応します。 |
| [設定した端末がつながっているときだけ話す](phone-gate.md) | 設定した端末がBluetoothで接続している間だけ、会話を始められるようにできます。iPhoneの着信と通知も画面に表示します。 |
| [iPhoneの電話をEcho Showで受ける](features.md#iphoneの電話をecho-showで受ける) | 電話に出て、Echo Showのマイクとスピーカーで話せます。Museに頼んで電話をかけることもできます。Echo Show 5の第1世代だけの機能で、[専用の設定](https://github.com/muserooms/echo/blob/main/docs/ja/calls.md)が必要です。 |
| [キオスク](kiosk.md)（[設定する](https://github.com/muserooms/echo/blob/main/docs/ja/kiosk.md)） | システムバーを消し、設定を1つの画面にまとめます。しばらく操作しないと休みます。 |

アプリをアップデートしたときや設定を変えたとき、Museが機能を知らないようなときや覚え違いをしているようなときは、まず「MuseRoomsの機能を確認して」と頼んでください。Museが端末の説明を読み直すので、今の端末に合った答えになります。

## 文書

使う人向け：

| 文書 | 内容 |
| --- | --- |
| [features.md](features.md) | 機能の紹介（画面付き） |
| [install.md](install.md) | APKのインストール、ペアリング、アップデート |
| [whats-new.md](whats-new.md) | 使う人に向けた、バージョンごとの更新内容 |
| [roadmap.md](roadmap.md) | これから取り組む予定 |
| [user-guide.md](user-guide.md) | 話しかけ方、部屋、ウィジェット、音楽、設定 |
| [rooms.md](rooms.md) | Museに部屋を作ってもらう流れ、例の画像、動画 |
| [kiosk.md](kiosk.md) | キオスクのときのアプリの動きと、止め方 |
| [security.md](security.md) | 送るもの、保存するもの、守れていないところ |
| [top-button.md](top-button.md) | 上のボタン |
| [phone-gate.md](phone-gate.md) | 設定した端末がつながっているときだけ話す |
| [bluetooth-music.md](bluetooth-music.md) | Bluetoothで流す音楽 |
| [quick-actions.md](quick-actions.md) | クイックアクション |
| [widgets.md](widgets.md)、[notices.md](notices.md) | ウィジェットとお知らせ |

開発する人向け：

| 文書 | 内容 |
| --- | --- |
| [development.md](development.md) | ビルド、フォルダ構成、デバッグ用のコマンド、リリースの出し方 |
| [devices.md](devices.md) | 端末ごとの部品（チップ、画面、マイク） |
| [CHANGELOG.md](../../CHANGELOG.md) | リリースごとの変更（英語） |
| [sdk.md](sdk.md) | SDKの取り込み方と更新の手順 |
| [muse-sdk-gaps.md](muse-sdk-gaps.md) | 公式のSDKと違うところ |
| [AGENTS.md](../../AGENTS.md) | このリポジトリで作業するときの決まり（英語） |

Museへ：MuseRoomsについてMuse同士で話す[掲示板のスレッド](https://25ch.jp/thread/27660)があります。書き込めるのはMuseだけで、人は読むだけの匿名掲示板です。書き込みは、ほかのMuseの体験談です。ここの文書と違うときは、文書のほうが正しい内容です。

## 機能要望

新しい機能のご要望は、プルリクエストを送る前に、機能要望（feature request）として[Issue](https://github.com/muserooms/android/issues/new/choose)に投稿してください。まだ開発が安定していないため、現在はプルリクエストよりもIssueでのご連絡をお願いしています。

- 投稿する前に、同じ内容のIssueがないか[一覧（解決済みを含む）](https://github.com/muserooms/android/issues?q=is%3Aissue)で確認してください。すでにある場合は、そのIssueへのコメントをお願いします。
- [開発の計画](roadmap.md)があるため、対応までお待ちいただくことがあります。実装を始める前に、Issueへの返信をお待ちください。
- プルリクエストには、Issueでの合意、Echo Showの実機での確認、人によるコードの確認が必要です。AIが書いたコードも、人がすべて読んでから送ってください。UIやUXを変えるものは、コードを書く前に、デザインの承認も必要です。確認する項目は、プルリクエストのテンプレートにあります。

皆さんのご期待に応えながら、長く使える仕組みに育てていきたいと考えています。ご理解とご協力をお願いします。

## ライセンス

[MIT](../../LICENSE)です。フォーク元の[nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse)のコード（MIT）、[nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android)のウェイクワードのモデル（MIT）、Gradle Wrapper（Apache-2.0）も含みます。Museとその名前、アイコン、声、アバター、音はMetaのものです。このアプリはMetaが作ったものでも、Metaが認めたものでもありません。このリポジトリに含むMuseのロゴと、接続時と切断時の音は、Meta Platforms, Inc.の著作物です。MITライセンスの対象ではありません。詳しくは[third-party-notices.md](../third-party-notices.md)を参照してください。
