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

## フォルダ構成

| 場所 | 中身 |
| --- | --- |
| `app/src/main/java/io/github/muserooms/service/` | 常駐サービス。接続、通話、ウェイクワード、端末のコマンド |
| `app/src/main/java/io/github/muserooms/ui/` | 画面。待機、部屋、ウィジェット、設定 |
| `app/src/main/java/io/github/muserooms/screen/` | 端末の画面サイズから計算するサイズと位置。Museに作らせるもののサイズにも使います |
| `app/src/main/java/io/github/muserooms/kiosk/` | キオスク（デバイスオーナーのポリシー） |
| `app/src/main/java/io/github/muserooms/audio/` | 接続時と切断時などの効果音の再生 |
| `app/src/main/java/io/github/muserooms/voice/` | 持ち主専用のウェイクワードの録音と検出、ウェイクワードに続く言葉の処理 |
| `gradle/libs.versions.toml` | 依存関係のバージョン。SDKは`museGadget` |
| `.github/workflows/` | CI（`ci.yml`）とリリース（`release.yml`）。CIはカバレッジとテストの結果を[Codecov](https://codecov.io/gh/muserooms/android)へ送る。認証はOIDCで行い、Secretsにトークンは置かない |
| `docs/ja/` | 日本語の文書 |

端末側のもの（キオスクの設定のスクリプト、システムのオーバーレイ、システムアプリ・WebView・SDKトークンのスクリプト）は、[muserooms/echo](https://github.com/muserooms/echo)にあります。持ち主専用のウェイクワードを学習するプログラムは、[muserooms/wakeword](https://github.com/muserooms/wakeword)にあります。

## 表示言語

アプリの表示言語は端末の言語に従います。標準は英語（`res/values/strings.xml`）で、翻訳のない言語の端末では英語で表示します。日本語は`res/values-ja/strings.xml`、簡体字中国語は`res/values-zh-rCN/`、繁体字中国語（台湾の用語）は`res/values-zh-rTW/`にあります。

言語を追加するときは、`res/values/strings.xml`を`res/values-<言語>/strings.xml`にコピーし、`translatable="false"`の付いた項目を除いて翻訳します。Android 13以降の「アプリの言語」の設定には、追加した言語が自動で表示されます。

- 画面に出す文言は、コードに書かず、文字列のファイルに入れます。文は部品をつなげて作らず、プレースホルダーを使って1つの文字列にします。
- プレースホルダーは番号付き（`%1$s`）で書き、`<xliff:g id="…" example="…">`で囲みます。翻訳する人が、何が入るかを確かめて語順を変えられます。
- 画面で「こう話してください」と案内する言葉は、アプリが聞き取れるものにします。その言語の言葉を`QuickIntent`、`QuickActions`、`EndWords`、`PhoneWords`と、`OwnerAsk`の返事に加え、テストも書きます。
- 数を数える文言には`<plurals>`を使い、その言語に必要な形を用意します。
- 日付の書式と語の列挙は、Androidがロケールごとに用意している形式を使います。

文言が足りない言語や、プレースホルダーが合わない文言があると、`lintDebug`が失敗します。CIでも実行します。デバッグビルドには、確認用の疑似ロケールが2つあります。`ACTION_PREVIEW_LOCALE`で、`en-XA`（長い文字列）と`ar-XB`（右から左）を指定します。

## Museとの接続

Museとの接続は、[muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android)の`GadgetService`が担当します。公式のSDKの動作と名前に合わせた、単体で使えるフォークです。公式のSDKと違うところは[muse-sdk-gaps.md](muse-sdk-gaps.md)、フォーク元からの変更は[fork-changes.md](fork-changes.md)にあります。

## Home Assistantのクイックアクション

Museは`quick.add`で操作を登録します。3つの`home.*`は登録する操作の中だけで使えます。たとえば照明のオンとオフを切り替えるには、`steps`に次の操作を入れます。

```json
{"command":"home.toggle","params":{"entity":"light.living_room"}}
```

`QuickActions`は登録時と読み込み時に内容を確かめます。パラメーターは`entity`だけです。ピリオドの両側には半角英小文字と数字を使い、語の間にアンダースコアを1つ置けます。通話を切ったあと、`MuseRoomsRuntime`が`Dispatchers.IO`で順に実行します。Home Assistantの操作のたびにペアリングIDを確認します。

`HomeAssistant`はOkHttpを使い、保存したベースURLの下の`/api/services/light/toggle`に`{"entity_id":"light.living_room"}`をPOSTします。タイムアウトは1回につき3秒です。リダイレクトには従わず、接続も再試行しません。未設定のときや失敗したときは警告を記録し、次の操作に進みます。`HomeAssistantTest`はループバックのサーバーとテスト用の認証情報を使います。HTTPの制限は[security.md](security.md)を参照してください。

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
| `ACTION_CHECK_UPDATE` | 新しいバージョンを今すぐ確かめる。`--ez install true`で、あれば入れる（入れるのはリリースビルドのみ） |
| `ACTION_PREVIEW_UI --es mode <名前>` | 画面の見た目を見本の状態にする。`standby`、`clock`（時刻を固定）、`conversation`、`video_call`、`now_playing`、`speaking`、`thinking`、`warning`、`phone_ringing`、`phone_talking`、`muse_calling`（電話の見本）、`setup1`〜`setup4`など。`reset`で戻す |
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
