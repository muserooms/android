# フォーク元からの変更

このリポジトリ（[muserooms/android](https://github.com/muserooms/android)）は、[nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse)のフォークです。

作業用のブランチは`main`です。フォーク元の`main`は、ブランチ`upstream`にそのまま置いています。フォーク元の`main`はPR #43（コミット`a64acb5`）までマージ済みです。フォーク元でまだマージされていないPR #39（v0.3.0候補のアプリ側）も取り込んでいます。差分の全体は`git diff upstream main`で確認できます。

フォーク元にない変更を、以下に分類して挙げます。表の「場所」は、`app/src/main/java/io/github/muserooms/`からの相対パスです。

## 対象の端末

| 内容 | 場所 |
| --- | --- |
| LineageOS 18.1を入れたEcho Show 5の第1世代（`checkers`）で使う。フォーク元は第2世代（`cronos`）向け | README |
| キオスク。アプリをデバイスオーナーにすると、画面をこのアプリに固定する。デバイスオーナーとして登録するクラス`io.github.muserooms.kiosk.KioskAdminReceiver`は、名前を変えると登録が外れるので変えない | `kiosk/Kiosk.kt`、`res/xml/kiosk_device_admin.xml` |
| システムバーの高さを0にして消すオーバーレイ | [muserooms/echo](https://github.com/muserooms/echo) `overlays/nobars/` |
| 本体上部のマイクのボタンのキーレイアウト | [muserooms/echo](https://github.com/muserooms/echo) `scripts/gpio-privacy-button.kl` |
| 画面の配置と、Museに作らせる部屋の動画・ウィジェットのサイズを、端末の画面サイズから計算する。960×480では以前と同じ | `screen/ScreenGeometry.kt`、`screen/DisplayGeometry.kt` |

## 待機画面とアバターの部屋

| 内容 | 場所 |
| --- | --- |
| 待機画面に、Museが作った部屋の動画を表示する。昼と夜の動画、横にゆっくり動く1440×480のパノラマ、通話の状態ごとの短い動画を使う | `ui/RoomView.kt`、`service/RoomControls.kt` |
| 生成した動画はそのまま使い、キャラクターを切り抜いて背景に合成することはしない。この方針はMuseに渡す説明にも書いてある | `service/RoomControls.kt` |
| 動画を生成する前に、Museが作る内容をユーザーと話して決め、「こんな感じでいい？」と確かめて了承をもらってから作り始めるよう、説明に書いた。作り直しも同じ | `service/RoomControls.kt` |
| 説明の最初に、何より優先する条件を3つ書いた。キャラクターの大きさ、背景の全景のフレーミングの一致、キャラクターのデザインの一致。1つでも外れた動画は作り直す。ただし体の大きさは、参照画像から身長の6%ほど（この画面で24px）までのずれは同じとみなす。作り直しは1本につき2回までにして、トークンを使いすぎないようにする | `service/RoomControls.kt` |
| フォーク元の待機中の動き（`StandbyMotion.kt`）を削除した | — |
| 左上のMuseのマークで、接続中、切断、休止中を表す。Museが端末のコマンドを使っている間と、聞き取っている間は、マークの中の色が動く | `ui/MainActivity.kt`、`service/MuseBusy.kt` |
| MuseのVMが休止中のときは、Museが寝ている動画と控えめな案内を表示する。再接続のループではVMを起こさない | `ui/MainActivity.kt`、`service/MuseRoomsRuntime.kt` |
| 休んでいる間は、画面の明るさを10%に下げる | `ui/MainActivity.kt` |

## ウィジェット、お知らせ、スペース

| 内容 | 場所 |
| --- | --- |
| Museが作った小さなパネル（ウィジェット）を待機画面の左右に表示する。重ねて表示できる。zipで複数のファイルをまとめて送ることも、データだけを更新することもできる（[widgets.md](widgets.md)） | `service/WidgetControls.kt` |
| `display.card`のメモを、ウィジェットのスタックの中にカードとして表示する | `service/WidgetControls.kt` |
| お知らせ。決まった時刻にMuseがウィジェットを作り直す（[notices.md](notices.md)） | `service/NoticeControls.kt` |
| 頼まれると、アプリの中のブラウザ（WebView）を全画面で開く。muse.aiのスペースのほか、どのサイトでも開け、アドレス欄で移動と検索ができる。Museもページを読み、クリック、入力、スクロール、戻るができる。Museに任せるか自分で操作するかを切り替えられる | `service/SpaceControls.kt`、`service/BrowserControls.kt`、`ui/MuseWebPanel.kt` |

## 通話

| 内容 | 場所 |
| --- | --- |
| Museをタップすると会話を始められる。通話中にタップすると割り込める。左右をタップすると、その側のウィジェットを開く | `ui/MainActivity.kt` |
| 会話は、すりガラス風のカードに字幕で表示する。Museの最新の返事を明るく表示し、新しい行は下からせり上がる | `ui/MainActivity.kt` |
| 画面のふちの光が、話している声と聞いている声の大きさに合わせて広がる | `ui/MainActivity.kt`、`service/VoiceLevel.kt` |
| 通話中は画面を左右に分け、Museが表示したウィジェットを片側に出す | `ui/MainActivity.kt` |
| 終話ボタンを右下に表示する。通話が終わる数秒前から、色で知らせる | `ui/MainActivity.kt` |
| 「さようなら」などの終わりの言葉だけを言うと、通話を終える | `service/EndWords.kt` |
| `sound.speak`で、通話の外でもMuseの読み上げの声のMP3を流し、その間は部屋を話している動画（`speak`）にする。声は会話のときと同じ通話の音量で鳴らし、その間はスマホの音楽を小さくする。作っていたものができたときなど、伝えるだけのときに使う（会話は`muserooms.call`）。どちらも、Museは先に持ち主が近くにいるかを確認できる（`phone.nearby`）。SDKではなくアプリのコマンド | `service/MuseRoomsRuntime.kt`、`ui/MainActivity.kt` |
| `muserooms.call`で、Museから持ち主に電話をかけられる（続けて話したいとき用）。着信カードにアバターの名前と用件を出し、Museが作った録音（用件を簡潔に入れ、はいかいいえで答えられる声がけのMP3）を流す。Museは同じ言葉を先にチャットにも書き、チャットのログが声がけから始まるようにする。録音が終わると、着信カードを出したままマイクを15秒開いて返事を聞く。最初の言葉が「いいよ」（うん、はい、どうぞ）で、待って・忙しい・あとでのような先延ばしの言葉がなければ（「いいよ、どうした？」も可）、その通話のまま会話にする（セッションは1つ）。断る言葉、ほかの言葉、無言なら切る。応答のボタンでは、返事なしですぐ会話にする。録音の間は部屋の音はMuseに届かない | `service/MuseRoomsRuntime.kt`、`service/CallCoordinator.kt`、`service/OwnerAsk.kt`、`ui/MainActivity.kt` |
| 「Hey Muse、次の曲」「天気予報を表示して」のように決まった言葉だけを言うと、会話の画面を開かずに操作して通話を終える。言葉はMuseに頼んで登録もできる（[quick-actions.md](quick-actions.md)） | `service/QuickActions.kt`、`service/QuickMusic.kt` |
| 送信できなかった通話終了の通知を、あとで再送する（フォーク元のPR #39から） | `service/PendingEndCalls.kt` |
| 接続の前にペアリング情報を読み込んでおき、通話を早く始める | `service/MuseRoomsRuntime.kt` |
| マイクを実際のサンプリングレート（Echo Show 5では16kHz）で開き、24kHzへの変換はSDKで行う。Androidの線形補間によるリサンプリングを通すと、日本語の発音の「Hey Muse」を逃しやすい | `service/AudioCaptureLoop.kt` |
| 通話の終了処理が（名前解決の待ちなどで）8秒を超えたら、完了を待たずに、次の通話とウェイクワードの聞き取りを始められるようにする | `service/MuseRoomsRuntime.kt` |
| ウェイクワードを聞いていない理由、しきい値に届かなかったスコア、接続に失敗した理由をログとサービスのダンプ（`dumpsys`）に残す。デバッグビルドでは、検出器に入力した音声の書き出し（`ACTION_MIC_TAP`）と、WAVファイルのスコアの計算（`ACTION_WAKE_TEST`）ができる | `service/AudioCaptureLoop.kt`、`service/MicTap.kt` |
| 持ち主の声に反応する、自分専用のウェイクワード。Echo Showで録音し、Museが[muserooms/wakeword](https://github.com/muserooms/wakeword)で学習して登録する | `voice/`、`service/WakeWords.kt`、`service/WakeWordSetup.kt`、`service/WakeWordCommands.kt` |
| 設定した端末がBluetoothで接続している間だけ話せるように、スイッチで切り替えられる（[phone-gate.md](phone-gate.md)） | `service/PhoneGate.kt` |
| 端末からBluetoothで流す音楽を再生中のカードに表示し、Museから操作と再生キューの確認ができる（[bluetooth-music.md](bluetooth-music.md)） | `service/BluetoothMusic.kt`、`service/BluetoothMusicModel.kt`、`service/MediaControls.kt` |
| 会話の間は音楽の音量を下げ、Museの声と効果音は通話の音で同じ大きさに流す（[bluetooth-music.md](bluetooth-music.md)） | `service/CallVolume.kt` |
| Bluetoothのジャケット写真（AVRCPのカバーアート）を有効にするオーバーレイ | [muserooms/echo](https://github.com/muserooms/echo) `overlays/bt-coverart/` |
| 接続時と切断時の音を`res/raw`から鳴らす。音のファイルはMetaの著作物であることを明記して、リポジトリに入れている | `audio/AndroidAudioEngine.kt` |

## 上のボタンと休む画面

詳しくは[top-button.md](top-button.md)を参照してください。

| 内容 | 場所 |
| --- | --- |
| 上のボタンを短く押すと、画面が休む。長く押すと、マイクが切れる | `ui/MainActivity.kt`、`service/AudioCaptureLoop.kt` |
| マイクのスイッチの状態をsysfsから読む。マイクが切れた直後に、画面のふちを赤く光らせる | `service/AudioCaptureLoop.kt` |
| エラーのときの画面のふちの赤は、エラーが出てから8秒だけ表示する。メッセージは残る | `ui/MainActivity.kt` |
| ウィジェット、音楽の再生カード、前回の会話のカードの背景を、会話のカードと同じすりガラス（部屋の動画をぼかしたもの）にした。ウィジェットのページの背景は、透明か薄い色にするようMuseに伝える | `ui/MainActivity.kt`、`service/WidgetControls.kt` |
| 前回の会話のカードと会話のカードで、1つのウィンドウ（すりガラスと枠）を共有する。前回の会話のカードをタップすると、ウィンドウはそのままで、中身だけが会話に変わる | `ui/MainActivity.kt` |
| 無音で終わるまでの時間は、Museの返事を最後まで流し終えてから数える。会話の上限に来ても、Museが話している途中なら話し終わるまで待つ（最大2分）。SDK v0.6.5 | `gradle/libs.versions.toml` |
| 会話の上限を5分から30分にした。黙っている会話は、これまでどおり無音の時間で終わる | `service/MuseRoomsRuntime.kt` |
| 操作しない時間が続くと、ボタンを押したときと同じように休む。この場合は、休んでいる間も「Hey Muse」を聞き取る | `ui/MainActivity.kt` |

## 接続

| 内容 | 場所 |
| --- | --- |
| 制御用の接続は、SDKの`GadgetService`が担当する。フォーク元はアプリの中のループで接続していた | `service/MuseRoomsRuntime.kt`、`service/LinkCoordinator.kt` |
| Wi-Fiが戻ったら、すぐに再接続する。再接続のボタンはない。2分たっても切断したままのときだけ、文字で知らせる | `service/MuseRoomsRuntime.kt` |
| ペアリングがなくなったら、前の持ち主のデータを消す | `service/MuseRoomsRuntime.kt` |
| クラッシュレポートは、初期設定では送らない | `service/MuseRoomsRuntime.kt` |

## 設定画面

| 内容 | 場所 |
| --- | --- |
| 設定はMuseのマークから開く。ホーム画面のボタンは削除した | `ui/MainActivity.kt` |
| 項目をまとめて並べた。自動で休むまでの時間（オフも選べる）、無音で終了するまでの時間、「Hey Muse」で会話を始めるかどうか、設定した端末がつながっているときだけ話すスイッチと端末 | `ui/MainActivity.kt`、`res/values*/strings.xml` |
| 部屋の動画の生成サイズを選べるようにした。「½（拡大して表示）」では、Museが縦横半分の動画を作り、端末が2倍に拡大して表示する。Museの利用枠の消費を抑えるため | `service/SceneSize.kt`、`service/RoomControls.kt`、`ui/MainActivity.kt` |

設定の「音声操作」でHome Assistantを設定すると、登録した[クイックアクション](quick-actions.md)で機器をオン、オフにしたり状態を切り替えたりできます。`service/HomeAssistant.kt`がOkHttpを直接使います。

## SDKと依存関係

詳しくは[sdk.md](sdk.md)を参照してください。

| 内容 | 場所 |
| --- | --- |
| SDKは、フォークした[muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android)をJitPackから取得する。フォーク元はnuitsjp/muse-gadget-androidを使う | `gradle/libs.versions.toml` |
| 依存関係のバージョンを、Gradleのバージョンカタログにまとめた | `gradle/libs.versions.toml` |
| `museGadgetSdkDir`を指定すると、ローカルのSDKでビルドできる | `settings.gradle.kts` |
| 公式のSDKと異なる点をまとめた（[muse-sdk-gaps.md](muse-sdk-gaps.md)） | `docs/`、`docs/ja/` |

## 開発

| 内容 | 場所 |
| --- | --- |
| GitHub Actionsでビルド、テスト、lintを実行する。アクションはメジャーバージョンで指定し、コミットはlockfileで固定する。依存関係はDependabotで更新する | `.github/` |
| テストを追加した。対象は、設定した端末の接続による会話の制限、Bluetoothの音楽、終わりの言葉、再送、ウィジェットのzip、お知らせの予定など | `app/src/test/` |
| 文書は英語と日本語の両方を用意する。英語は`README.md`と`docs/`、日本語は`docs/ja/`に置く。作業の決まりはAGENTS.mdに書いた | `README.md`、`docs/`、`docs/ja/`、`AGENTS.md` |
| フォーク元にあったWebサイトとCloudflareへのデプロイは、フォーク元で別のリポジトリに移ったため、このリポジトリにはない | — |

## Metaの著作物と、リポジトリに含めていないもの

Museのロゴと、接続時と切断時の音は、Meta Platforms, Inc.の著作物であることを明記して、リポジトリに入れています（[third-party-notices.md](../third-party-notices.md)）。`app/src/debug/`はローカルの設定なので、リポジトリには入れていません。
