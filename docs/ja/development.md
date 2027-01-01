# 開発

MuseRoomsを自分でビルドしたり、変更したりする人に向けた説明です。使うだけなら、[install.md](install.md)の手順でリリースのAPKを入れてください。作業の決まり（コミット、文書、公開リポジトリでの注意）は[AGENTS.md](../../AGENTS.md)にあります。

## ビルド

Git、JDK 17以降、Android SDK（`platforms;android-35`）が必要です。`ANDROID_HOME`を設定するか、`local.properties`に`sdk.dir=<場所>`と書いてください。SDKのネイティブライブラリはビルド済みのものをJitPackから取得するので、NDKは不要です。

```sh
git clone https://github.com/muserooms/android.git
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
```

SDKをJitPackから取得せず、ローカルのクローンからビルドするときは、`local.properties`に`museGadgetSdkDir=../muse-gadget-android`と書きます。詳しくは[sdk.md](sdk.md)を参照してください。

自分でビルドしたAPKは、ビルドした人の鍵で署名されます。リリースのAPKとは署名が違うので、互いに上書きインストールできません。乗り換えるときは、[install.md](install.md)の「自分でビルドしたAPKから乗り換える」を参照してください。

Metaの音（`res/raw/earcon_*.wav`）とMuseのロゴ（`res/drawable/ic_wave.png`、画面のマーク）は、リポジトリに入れています。アプリのアイコン（`res/drawable-nodpi/ic_launcher_foreground.webp`）は、Museが作ったJollyの画像から作ったもので、同じく一覧に載せています。これらはMeta Platforms, Inc.の著作物で、MITライセンスの対象ではありません（[third-party-notices.md](../third-party-notices.md)）。`app/src/debug/`はローカルの設定だけで、リポジトリには入れません。

## 画面のテスト

単体テストでは、画面もパソコンで描いて確かめます。[Robolectric](https://robolectric.org)（Android 11、Echo Show 5の大きさ）と[Roborazzi](https://github.com/takahirom/roborazzi)を使います。最初の実行では、Androidの本体（約130MB）をダウンロードします。

- テストには`@RunWith(RobolectricTestRunner::class)`を付け、`OnScreen()`を使います。`show`で画面に出し、`tap`でその文字のボタンを押し、`texts`で読める文字を調べます。`FakeControls`は機能の代わりをし、画面から頼まれたことを記録します。
- `view.looksLike("name")`は、`app/src/test/screens/name.png`と見比べます。違うとテストは失敗し、比べた画像が`app/build/outputs/roborazzi/`に残ります。
- 画面を意図して変えたときは、`./gradlew :app:testDebugUnitTest -Pscreens=record`で画像を作り直し、1枚ずつ見てからコミットします。名前や文章は架空のものだけを使います。
- 動画、すりガラス、Webページは描けません。Echo Showで確かめます。

## フォルダ構成

| 場所 | 中身 |
| --- | --- |
| `app/src/main/java/io/github/muserooms/service/` | 常駐サービス。アプリを動かし続けます。機能ごとの処理は、それぞれのフォルダーにあります。`MuseRoomsRuntime.kt`は、各機能のクラスをつなぎます。新しい処理を足すときは、ここに書かずに専用のクラスを作ります |
| `app/src/main/java/io/github/muserooms/base/` | どの機能からも使える小さな部品。メインスレッドでの後からの実行（`MainSteps.kt`）、失敗しても続ける繰り返し処理（`GoingOn.kt`）、ファイルの丸ごとの書き換え（`WholeFile.kt`）と暗号化（`SealedFile.kt`）、画面の文（`AppStrings.kt`）、Museから届いた値の確認（`CommandArgs.kt`）、`dumpsys`に出す最近の出来事（`CallDiagnostics.kt`）、見本の画面に使う架空の人と曲（`PreviewSamples.kt`）です。ここからは、アプリのほかのフォルダーを使いません |
| `app/src/main/java/io/github/muserooms/state/` | アプリの今の状態。画面とすべての機能が使います。`MuseRoomsUiState.kt`には、画面の段階や会話の進み具合が入っています。スマホの電話（`PhoneCalls.kt`）、会話が失敗した理由（`CallFailure.kt`）、会話先のチャット（`ChatTargets.kt`）もここにあります。状態を変えるクラスは、各機能のフォルダーにあります。ここからは、アプリのほかのフォルダーを使いません |
| `app/src/main/java/io/github/muserooms/music/` | 音楽と、その音量。アプリのほかの部分は`MusicPlayer.kt`を使い、どのプレーヤーを使うかは`Music.kt`だけが知っています。今あるプレーヤーは、Bluetoothで流す音楽の`bluetooth/BluetoothMusic.kt`だけで、`music/bluetooth/`にある次のクラスをAndroidとつなぎます。`PhoneMusic.kt`が画面に出す内容をまとめ、`MusicConnection.kt`が端末のプレーヤーへの接続と再接続を行います。`MusicWord.kt`は端末の知らせをどこまで信じるかを決め、`MusicOrders.kt`は音楽の再生と停止を、`MusicCommands.kt`はMuseのコマンドの実行を受け持ちます。端末内のほかのプレーヤーは、`MediaControls.kt`が見つけ、`OtherPlayer.kt`が同じコマンドで操作します。`MediaAccessService`は`service/`に残しています。Androidが通知へのアクセスの許可を、クラスの場所と名前で覚えているためです |
| `app/src/main/java/io/github/muserooms/notice/` | 端末に届く通知。どこから来たものも共通の形（`Notice.kt`）で扱います。`PhoneNotices.kt`が通知を受け取り、ほかへ渡します。画面に出すのは`ShownNotices.kt`、Museのために暗号化して残すのは`KeptNotices.kt`（中身は`NoticeLog.kt`）です。アプリの一覧と持ち主の設定は`NoticedApps.kt`、アプリのアイコンは`AppIcons.kt`、電話についての通知の見分けは`CallNotice.kt`が扱います |
| `app/src/main/java/io/github/muserooms/notice/iphone/` | iPhoneの通知と着信。`AncsLink.kt`（接続と、つなぎ直し）が受け取ります。`AncsSetup.kt`が接続から最初の通知までを順に進め、`AncsAsks.kt`がiPhoneへの問い合わせを1つずつ書き込みます。`AncsRadio.kt`はBR/EDRとLEのどちらでつなぐかを選び、`Ancs.kt`はAppleの形式を読み書きし、`AncsRouter.kt`は通知の意味を判断します。これらはAndroidのクラスを使いません。Bluetoothの操作は`AncsBluetooth.kt`が行い、`AncsClient.kt`が両方をつなぎます。`IPhoneNotice.kt`は、iPhoneから届いた通知を共通の形（`Notice`）に直します |
| `app/src/main/java/io/github/muserooms/notice/scheduled/` | Museが予定するお知らせ。`NoticeControls.kt`が今の一覧を持ち、`NoticeSender.kt`が時刻になるとMuseに送ります。1つの予定は`ScheduledNotice.kt`、保存は`NoticeStore.kt`、Museのコマンドは`NoticeCommands.kt`にあります |
| `app/src/main/java/io/github/muserooms/phone/` | 持ち主のスマホと、その通話。`OwnerPhone.kt`が、次のフォルダの部品をまとめます。`nearby/`は、どのスマホを使うか（`ChosenPhone.kt`）、つながっている間だけ話せるようにする処理（`PhoneGate.kt`）、Bluetoothの接続を見る処理（`PhoneWatcher.kt`）と、こちらから接続する処理（`PhoneReach.kt`）、電波の強さで持ち主が近くにいるかを判断する処理（`PhoneSignal.kt`）です。`calls/`はハンズフリーの接続（`HandsFree.kt`）と今の通話や履歴、`sound/`は通話の音、`recording/`は通話の録音、`contacts/`は連絡先です。これらのフォルダは、`phone/`直下のクラスを使いません。通話の進み具合は`OwnerCalls.kt`と`CallSources.kt`、スマホについてのMuseのコマンドは`PhoneCommands.kt`が受け持ちます。`CallOut.kt`はMuseの頼みで電話をかけ、`CallAside.kt`はMuseと話す間、通話を保留します |
| `app/src/main/java/io/github/muserooms/talk/` | Museとの会話。Museとの会話は、`Conversation.kt`（開始、終了、切る操作）、`CallTalk.kt`（会話の間の処理）、`FreshSessions.kt`（VMへの接続）、`ActiveCall.kt`（今どの会話が続いているか）に分かれています。Museからの電話は`MuseRing.kt`です。`MuseSound.kt`がMuseの音を、`MuseSpeech.kt`が録音された声を鳴らし、その間は`MusicUnderTalk.kt`が音楽を小さくします。ビデオ通話の映像は`LiveVideo.kt`です。会話先のチャットとその切り替えは`chat/`（`ChatController.kt`）にあります。クイックアクションは`quick/`で、会話の画面を開かずに短い頼みを実行します。`QuickActions.kt`が登録した言葉とオン・オフを持ち（保存は`QuickStore.kt`、Museのコマンドは`QuickCommands.kt`）、`BuiltInPhrases.kt`と`QuickIntent.kt`が、登録しなくても使える言葉を読み取ります。Museにも同じ言葉が聞こえるので、音楽の操作が二重に動かないように`MusicOnce.kt`が防ぎます |
| `app/src/main/java/io/github/muserooms/wake/` | マイクと、Museを起こす言葉。`AudioCaptureLoop.kt`がマイクを開き、聞こえた音をどう扱うかは`Hearing.kt`が決めます。`MicSharing.kt`がほかのアプリのマイクの使用を見ます。`WakeWords.kt`が言葉を保存し、`WakeWordSetup.kt`が持ち主専用の言葉を用意します。Museを起こす言葉の設定は`WakeSettings.kt`です。声の録音は`VoiceTaking.kt`が始め、`VoiceRecorder.kt`が保存します。言葉を聞き分ける処理は`voice/`にあります |
| `app/src/main/java/io/github/muserooms/link/` | Museとの接続と、端末の持ち主。Museとの接続は、`MuseLink.kt`（制御用の接続とSDKのサービスのイベント）と`NetworkReturn.kt`（ネットワークが戻ったときの接続）に分かれています。その接続を使って、`AvatarRounds.kt`がアバターを取得します。ペアリングは、`PairingWindow.kt`（スマホがペアリングできる時間）と`Pairing.kt`（持ち主の切り替え）に分かれています。`EndCallSender.kt`は、Museが確認するまで会話の終了を送り直します。`SavedOwner.kt`が保存済みの持ち主の情報を画面に出します |
| `app/src/main/java/io/github/muserooms/command/` | Museが端末に頼めること。Museが送れるコマンドは`MuseCommands.kt`で作ります。この端末の説明は`DeviceGuide.kt`がMuseに伝えます。Museが使う機能を足すときは、その機能のフォルダに`Feature`（`base/Feature.kt`）を1つ作ります。読み込むもの、コマンド、そのうちクイックアクションで使えるもの（`base/QuickStep.kt`）、説明、持ち主について保存するものを、そこにまとめます。次に、`Features.kt`の一覧に1行足します。動いているアプリに頼むこと（`FeatureHome.kt`）は、その行で渡します。持ち主について保存したものは、ペアリングの解除のときに`OwnerData.kt`が消します |
| `app/src/main/java/io/github/muserooms/ask/` | 持ち主への確認。Museに持ち主の許可が要るときに使います。`MuseReadGate.kt`は、Museがスマホや周りの情報を読む前に確認します。`CommandPermissions.kt`は、足りない権限があるときにAndroidの設定を開きます。声で答えられる質問は`OwnerAsk.kt`が持ち、返事の言葉の意味は`OwnerAnswers.kt`が判断します。返事の言葉は、言語ごとに`JapaneseAnswers.kt`、`EnglishAnswers.kt`、`ChineseAnswers.kt`にあります。パスコードは`OwnerPin.kt`です。使うのは`base/`だけです |
| `app/src/main/java/io/github/muserooms/room/` | カードの後ろに見える、Museが作る部屋。`RoomControls.kt`が部屋の画像と動画を扱います。ファイルの保存は`SceneStore.kt`、Museのコマンドは`RoomCommands.kt`、作り方の説明は`RoomGuide.kt`です。Museが画面に留めたメモは`PinnedNotes.kt`が保存します。画面の休止は`ScreenRest.kt`です |
| `app/src/main/java/io/github/muserooms/widget/` | ウィジェット。保存されているウィジェットの一覧と、今どれを表示するかは`WidgetControls.kt`が持ちます。ほかのファイルは[widgets.md](widgets.md)にあります |
| `app/src/main/java/io/github/muserooms/browser/` | ブラウザの、画面以外の部分（画面は`ui/browser/`）。`SpaceControls.kt`は開いているページ、`BrowserControls.kt`は誰がブラウザを操作しているかを持ちます。ページの読み取りと操作は`BrowserActions.kt`と`PageScripts.kt`、開けるアドレスの判断は`WebAddress.kt`、Museのコマンドは`BrowserCommands.kt`、説明は`BrowserGuide.kt`です |
| `app/src/main/java/io/github/muserooms/sensor/` | 端末が周りを測るもの。`Sensors.kt`が、明るさ、画面の明るさ、持ち主が近くにいるかを扱います。今の値と、直近1日の記録（`SensorDiary.kt`、`SensorLog.kt`）があります。Museのコマンドは`LightCommands.kt`です |
| `app/src/main/java/io/github/muserooms/files/` | どの機能も使えるファイルの扱い。`VmFiles.kt`は、MuseがVMで作ったファイルを受け取ります（分けて読むのは`VmDownload.kt`）。`Media.kt`は画像や動画の中身を調べ、`Pictures.kt`は画面に合う細かさで画像を読み込みます。機能のフォルダは使いません |
| `app/src/main/java/io/github/muserooms/update/` | アプリの更新。`AppUpdater.kt`が、持ち主が決めた時刻（`UpdateTimes.kt`）か、頼まれた時に更新します。GitHubへの確認は`UpdateCheck.kt`が1分に1回までにします。新しいバージョンを探してダウンロードするのは`Releases.kt`、端末に入れるのは`kiosk/AppInstaller.kt`です。更新を待つべきかは`UpdateMoment.kt`が判断します。持ち主向けの更新内容は`WhatsNew.kt`です。`UpdateNews.kt`がアプリの更新をMuseに伝えます |
| `app/src/main/java/io/github/muserooms/admin/` | 保守や動作の確認に使う、ADBからのコマンド。見本の画面は`UiPreview.kt`です。ADBからのコマンドを足すときは、種類ごとの`Admin…Commands.kt`に入れます。`AdminCommandReceiver`は`service/`に残しています。スクリプトと文書が、場所を含む名前で呼び出しているためです |
| `app/src/main/java/io/github/muserooms/ui/` | 画面。待機、部屋、ウィジェット。設定、パスコードの入力、持ち主に確認するカードは`ui/settings/`にあり、`OwnerScreens`がまとめています。文字やボタンの見た目（`Look.kt`）、質問に使うカード（`MuseCard.kt`）など、どの画面でも使う部品は`ui/common/`、カードの後ろのすりガラスは`ui/glass/`、ブラウザは`ui/browser/`（`Browser`。上のバーは`BrowserBar`、ページは`WebPages`）にあります。状態に合わせて何を表示するかは、Viewを使わないクラスで決めます。`ScreenPlan.kt`（どの層を表示するかと、Museの立つ位置。層の重ね順は`ScreenLayers.kt`の一覧だけで決めます）、`room/SceneLoop.kt`（Museが作ったどの動画を繰り返すか）、`status/EdgeLight.kt`（画面のふちの光）です。画面の部品は`MuseRoomsRuntime`を直接呼ばず、使う機能の操作（`TalkControls`、`PhoneControls`、`PairingControls`、`WakeControls`）だけを受け取ります。それらは`service/ScreenControls.kt`が作ります。`MainActivity.kt`は、部品を作ってつなぎます。新しい部品を足すときは、ここに書かずに専用のクラスを作ります |
| `app/src/main/java/io/github/muserooms/ui/standby/` | 待機画面。時計と日付（`HomeClock`）、下に出す1行の案内（`StandbyNotice`が内容を決め、`NoticePill`が表示する）、会話カード、音楽カードと再生リスト、ウィジェットのカードと重なり、スマホの通知。`StandbyScreen`がこれらを作り、どれを優先して表示するかを調整する。画面のほかの状態は`MainActivity`が伝える |
| `app/src/main/java/io/github/muserooms/ui/mark/` | Museのマーク。何を表すか（`MarkState`）、描き方（`MarkArt`）、動き（`MuseMark`） |
| `app/src/main/java/io/github/muserooms/ui/rest/` | 画面の休止。いつ休み、何で戻るか（`RestKeeper`）と、画面を暗くする処理 |
| `app/src/main/java/io/github/muserooms/ui/input/` | タップ、スワイプ、戻るキー、上のボタンで何をするか。ここでは決めるだけで、実行するのは`MainActivity` |
| `app/src/main/java/io/github/muserooms/ui/status/` | どの画面の上にも少しの間だけ出すもの。音量、マイクのボタンの案内、コマンドの結果、画面のふちの光 |
| `app/src/main/java/io/github/muserooms/ui/call/` | 通話の画面。Museとの会話（`CallScreen`）、字幕を出すウィンドウ（`ConversationWindow`。出す文字は呼び出す側が渡す）、会話の横に出すウィジェット、スマホやMuseからの着信カード。`MainActivity`が作り、状態を渡す |
| `app/src/main/java/io/github/muserooms/ui/room/` | カードの後ろに見える部屋。どの動画を再生するか（`SceneClips`）、再生と停止の見張り、部屋を画面に合わせる計算と横の動き（`ScenePan`、`PanTouch`）、アバターの丸い枠、動画を切り替える間に出しておく静止画。`RoomView.kt`が組み合わせる |
| `app/src/main/java/io/github/muserooms/ui/setup/` | 初期設定の画面と、アップデートで増えた画面の判定（`SetupProgress`）、起動時に求める権限（`AppPermissions`） |
| `app/src/main/java/io/github/muserooms/screen/` | 端末の画面サイズから計算するサイズと位置。Museに作らせるもののサイズにも使います |
| `app/src/main/java/io/github/muserooms/device/` | 機種ごとの調整値。画面の文字やボタンの大きさ、休止中の明るさ、マイクの開き方、Museの声の出し方です（`DeviceProfile.kt`）。[機種ごとの調整](#機種ごとの調整)を参照してください |
| `app/src/main/java/io/github/muserooms/kiosk/` | キオスクと、アプリの新しいバージョンのインストール。`Kiosk.kt`は、キオスクがオンの間、画面を固定します。端末を管理するのは`DeviceManager.kt`で、今はデバイスオーナーであるこのアプリ自身です |
| `app/src/main/java/io/github/muserooms/audio/` | 音の大きさと、接続時や切断時などの効果音。`CallVolume.kt`は、Museが話す間に音楽を小さくし、後で戻します。Museの声は`VoiceOutput.kt`から出し、大きさは音楽に合わせます（`VoiceVolume.kt`、`VoiceSteps.kt`、`LoudVoice.kt`）。`PhoneQuiet.kt`は、スマホの音楽を鳴らさないようにします。`MicLoan.kt`は、ウェイクワード用のマイクを電話に貸します。ここからは、アプリのほかの機能を使いません |
| `app/src/main/java/io/github/muserooms/words/` | 話した言葉の照合。会話を終える言葉かどうかは`EndWords.kt`が判定します。言葉そのものは、クイックアクションやチャットの切り替えの言葉と合わせて`language/`に、言語ごとに1ファイルで置いています。言語を足すときは、ファイルを1つ足して`SpokenLanguage.kt`の一覧に加えます。`SpokenWords.kt`は話した言葉からウェイクワードを取り除き、`SameWords.kt`は少し書き方の違う同じ文を見つけます |
| `app/src/main/java/io/github/muserooms/voice/` | 「Hey Muse」（`HeyMuse.kt`。端末の言語に合わせてモデルを選びます）、持ち主専用のウェイクワードの録音と検出、ウェイクワードに続く言葉の処理 |
| `gradle/libs.versions.toml` | 依存関係のバージョン。SDKは`museGadget` |
| `.github/workflows/` | CI（`ci.yml`）とリリース（`release.yml`）。CIはカバレッジとテストの結果を[Codecov](https://codecov.io/gh/muserooms/android)へ送る。認証はOIDCで行い、Secretsにトークンは置かない。カバレッジは`cobertura.py`で形式を変えて、GitHubにも送る |
| `docs/ja/` | 日本語の文書 |

端末側のもの（キオスクの設定のスクリプト、システムのオーバーレイ、システムアプリ・WebView・SDKトークンのスクリプト）は、[muserooms/echo](https://github.com/muserooms/echo)にあります。持ち主専用のウェイクワードを学習するプログラムは、[muserooms/wakeword](https://github.com/muserooms/wakeword)にあります。

## 機種ごとの調整

アプリは画面の大きさに合わせて表示し、どの機種でも同じように動きます。機種によって別の値が必要なときは、`device/DeviceProfile.kt`の`MODELS`に、機種のコードネーム（`adb shell getprop ro.product.device`で確認できます）ごとに書きます。一覧にない機種では、標準の値を使います。

| 値 | 変わること | 標準 |
| --- | --- | --- |
| `screen.size` | 文字、ボタン、カードの大きさ。0.5〜1で指定し、小さくすると表示できる範囲が広がります | 1 |
| `screen.restPercent` | 休止中の画面の明るさ（%） | 10 |
| `mic.stereo` | マイクを48kHzのステレオ、音声処理なしで開き、片方のチャンネル（`right`）だけを使います。音は最大`mostGain`倍まで大きくします。開けないときは、標準の方法で開きます | 使わない |
| `voice.keepsCallVolume` | Museが話す間、Androidの通話音量を手で設定したままにします。スマホの通話の音量は、ほかの機種と同じように動きます | オフ |
| `voice.percent` | Museの声の大きさ。音楽に合わせた大きさを100として、1〜100で指定します | 100 |

- 書くのは、その機種で試した値だけです。試した方法をPull requestに書いてください。
- ほかのコードでは、機種の名前を調べずに、この値を使います。新しい種類の値が必要なときは、標準の動作を既定値にして`DeviceProfile`に足します。

今あるのは、Echo Show 8（第2世代、`athena`）の値です。LineageOS 18.1で使っている人の報告に基づいています。標準の方法では試験音が崩れ、ステレオでは崩れませんでした。また、会話を始めると通話音量が5段階の1から3に上がりました。報告した人は、手元で変更したアプリで試しています。このコードは、まだその機種で動かしていません。

## 表示言語

アプリの表示言語は端末の言語に従います。標準は英語（`res/values/strings.xml`）で、翻訳のない言語の端末では英語で表示します。日本語は`res/values-ja/strings.xml`、簡体字中国語は`res/values-zh-rCN/`、繁体字中国語（台湾の用語）は`res/values-zh-rTW/`にあります。

言語を追加するときは、`res/values/strings.xml`を`res/values-<言語>/strings.xml`にコピーし、`translatable="false"`の付いた項目を除いて翻訳します。Android 13以降の「アプリの言語」の設定には、追加した言語が自動で表示されます。

- 画面に出す文言は、コードに書かず、文字列のファイルに入れます。文は部品をつなげて作らず、プレースホルダーを使って1つの文字列にします。
- プレースホルダーは番号付き（`%1$s`）で書き、`<xliff:g id="…" example="…">`で囲みます。翻訳する人が、何が入るかを確かめて語順を変えられます。
- 画面で「こう話してください」と案内する言葉は、アプリが聞き取れるものにします。その言語の言葉を`words/language/`のファイルと`ask/`の返事の言葉に加え、テストも書きます。
- 数を数える文言には`<plurals>`を使い、その言語に必要な形を用意します。
- 日付の書式と語の列挙は、Androidがロケールごとに用意している形式を使います。

文言が足りない言語や、プレースホルダーが合わない文言があると、`lintDebug`が失敗します。CIでも実行します。デバッグビルドには、確認用の疑似ロケールが2つあります。`ACTION_PREVIEW_LOCALE`で、`en-XA`（長い文字列）と`ar-XB`（右から左）を指定します。

## Museとの接続

Museとの接続は、[muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android)の`GadgetService`が担当します。公式のSDKの動作と名前に合わせた、単体で使えるフォークです。公式のSDKと違うところは[muse-sdk-gaps.md](muse-sdk-gaps.md)にあります。

## ADBからの操作

アプリは、ADBからのブロードキャストを受け付けます。受け取るのはADB（`com.android.shell`）とシステムからだけです。

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a <アクション>
```

| アクション（`io.github.muserooms.`のあと） | すること |
| --- | --- |
| `ACTION_SET_TOKEN`、`ACTION_START_PAIRING`、`ACTION_STOP_PAIRING` | SDKトークンの登録とペアリング（[muserooms/echo](https://github.com/muserooms/echo)の`set-sdk-token.*`が使います） |
| `ACTION_START_CALL`、`ACTION_HANGUP` | 会話を始める、終える |
| `ACTION_KIOSK_ON`、`ACTION_KIOSK_OFF`、`ACTION_KIOSK_REMOVE_OWNER` | キオスク（[kiosk.md](kiosk.md)） |
| `ACTION_RESET_PIN` | 設定のパスコードを消す |
| `ACTION_CHECK_UPDATE` | 新しいバージョンを今すぐ確かめる。`--ez install true`で、あれば入れる（入れるのはリリースビルドのみ）。8秒以内に応答し、時間のかかる処理はバックグラウンドで続ける。結果はログ（`AppUpdater`）に出力する |
| `ACTION_PREVIEW_UI --es mode <名前>` | 画面の見た目を見本の状態にする。`standby`、`clock`（時刻を固定）、`conversation`、`side_chat`、`pictures`、`picture_full`、`call_failed`、`chat_gone`、`video_call`、`now_playing`、`speaking`、`thinking`、`warning`、`phone_ringing`、`phone_talking`、`muse_calling`（電話の見本）、`setup1`〜`setup4`など。`reset`で戻す |
| `ACTION_PREVIEW_LOCALE --es locale en-US` | デバッグビルドだけ。アプリの表示言語を端末と別にして、アプリを再起動する。空の値で端末の言語に戻す |
| `ACTION_MIC_TAP`、`ACTION_WAKE_TEST` | デバッグビルドだけ。ウェイクワードの検出器に入力した直前8秒の音声をWAVファイルに書き出す。WAVファイルを検出器に入力してスコアを返す |
| `ACTION_BROWSER`、`ACTION_OPEN_MUSE` | ブラウザの操作を、Museを通さずに試す（`ACTION_BROWSER`はデバッグビルドだけ） |

READMEのスクリーンショットは、`ACTION_PREVIEW_UI`の`clock`、`now_playing`、`conversation`と`ACTION_PREVIEW_LOCALE`を使って、見本の時刻と内容で撮っています。

## リリースの出し方

リリースは、GitHub Actions（`.github/workflows/release.yml`）が作ります。`vX.Y.Z`のタグをpushすると、次のことをします。

1. `app/build.gradle.kts`の`versionName`と、`CHANGELOG.md`の`## [X.Y.Z]`の節が、タグと合っているかを確かめます。
2. テストを実行し、リリース用のAPKをビルドして、Secretsの鍵で署名します。
3. GitHub Releaseを作り、APKと`SHA256SUMS`を付けます。説明文は、`whats-new.md`のそのバージョンの内容（英語と日本語）と、`CHANGELOG.md`のその節です。

出す人がすること：

1. `versionCode`を1つ上げ、`versionName`を新しいバージョンにします。
2. 4つの`whats-new.md`の見出し（英語は「Next version」、`docs/ja/`は「次のバージョン」、`docs/zh-CN/`は「下一版本」、`docs/zh-TW/`は「下一個版本」）を、`X.Y.Z - YYYY-MM-DD`に変えます。アプリの画面、Museの回答、リリースの説明に使われます。`CHANGELOG.md`の`## [Unreleased]`の内容を、日付つきの`## [X.Y.Z] - YYYY-MM-DD`の節に移します。
3. コミットしてpushし、タグをpushします。

   ```sh
   git tag -a vX.Y.Z -m "vX.Y.Z"
   git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push origin main vX.Y.Z
   ```

署名の鍵は、リポジトリのSecretsの`RELEASE_KEYSTORE_BASE64`（キーストアをBase64でエンコードしたもの）と`RELEASE_KEY_PASSWORD`に入れています。ビルドは、そのキーストアにある1つの鍵で署名します。鍵はリポジトリに入れません。鍵をなくすと、次のリリースを上書きインストールできなくなるので、管理する人が保管しておきます。アプリの自動アップデートも、署名の証明書が同じAPKしか入れません。鍵を変えると、配布済みの端末には自動で届かなくなります。

アプリが新しいバージョンを探すリポジトリは、`app/build.gradle.kts`の`UPDATE_REPOSITORY`（`muserooms/android`）です。フォークして自分で配るときは、ここを変えます。
