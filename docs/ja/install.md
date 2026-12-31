# インストール

[English](../install.md) · [简体中文](../zh-CN/install.md) · [繁體中文](../zh-TW/install.md)

MuseRoomsを使う人に向けた、インストールとペアリングの手順です。自分でビルドする場合は[development.md](development.md)を参照してください。

## 用意するもの

- Echo Show 5の第1世代か第2世代。アンロックして、Android 11以降（MuseRoomsはLineageOS 18.1で確かめています）を入れ、開発者向けオプションでUSBデバッグをオンにしておきます。アンロックの方法は、このリポジトリでは扱いません。そのあとのLineageOSの導入からキオスクにするまでは、[muserooms/echoの手順](https://github.com/muserooms/echo/blob/main/docs/ja/README.md)で通して行えます。MuseRoomsもその中で入ります。
- `adb`が使えるパソコン（Android SDK Platform-Tools）。
- Museのアカウントと、スマホのMuseアプリ。

## APKで入れる（おすすめ）

[GitHub Releases](https://github.com/muserooms/android/releases)にある、署名済みのAPKで入れることをおすすめします。リリースのAPKは、GitHub Actionsでビルドして署名しています。

1. 使うバージョンの`muse-rooms-vX.Y.Z.apk`と`SHA256SUMS`を、同じフォルダにダウンロードします。
2. ファイルが壊れていないか確かめます。`OK`と出れば問題ありません。

   ```sh
   shasum -a 256 -c SHA256SUMS
   ```

3. Echo ShowをUSBでつなぎ、インストールして起動します。

   ```sh
   adb install -r -g muse-rooms-vX.Y.Z.apk
   adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
   adb shell am start -n io.github.muserooms/io.github.muserooms.ui.MainActivity
   ```

リリースのAPKは、次の証明書で署名しています。確かめるときは、Android SDKの`apksigner verify --print-certs muse-rooms-vX.Y.Z.apk`で表示されるSHA-256と比べてください。

```text
e901ffb4561804868e9d433bbaf5b4e73bc75b933afba733fa42d6f426b0cd18
```

## セットアップとペアリング

起動すると、画面がセットアップを案内します。

1. [gadgets.muse.ai](https://gadgets.muse.ai/settings/sdk-tokens)でSDKトークン（`mgst_…`）を作ります。
2. トークンを登録します。画面で入力するか、[muserooms/echo](https://github.com/muserooms/echo)の`set-sdk-token.sh --open-pairing`（macOS、Linux）か`set-sdk-token.ps1 -OpenPairing`（Windows）でADBから送ります。スクリプトは、トークンを伏せて入力させるので、シェルの履歴に残りません。
3. スマホのMuseアプリで、設定 > デバイス > 開発者モード > コミュニティデバイスを許可をオンにします。画面に出ている`MuseGadget…`のデバイスを追加します。
4. 設定を開くときのパスコード（4〜8桁の数字）を決めます。「あとで」を選んでも、設定から決められます。

終わると待機画面になります。「Hey Muse」と言うか、画面をタップすると話せます。使い方は[user-guide.md](user-guide.md)を参照してください。

同じMuseとペアリングし直したときは、この端末で作ったサイドチャットを引き続き会話先に選べます。選んでいた会話先も引き継ぎます。会話先は設定の「会話先」で変えられます。別のMuseとペアリングしたときは、一覧に表示されません。

## アップデート

アプリは、起動して3分後と、そのあと6時間ごとに、GitHub Releasesに新しいバージョンがあるかを確かめます。新しいバージョンがあると、待機画面の下に「新しいバージョン：vX.Y.Z」と表示します。タップすると設定が開きます。

設定の「システム」の「アップデート」に、今のバージョンと日付、または新しいバージョンと日付を表示します。その下の「更新履歴」で、新しくなった点を見られます（[whats-new.md](whats-new.md)）。「確認」で今すぐ確かめ、「更新」で新しいバージョンを入れます。入れ終わると、アプリが起動し直します。会話の途中では入れず、会話が終わるのを待ちます。Museに「アップデートある？」「アップデートして」と頼むこともできます（`muserooms.update`）。

アップデートのあと、アプリはEcho Show専用のチャット（お知らせと同じチャット）で、MuseRoomsが更新されたことをMuseに一度だけ伝え、部屋の案内を読み直すよう頼みます。Museは、新しいバージョンの機能をもとに答えるようになります。送るのはバージョンの番号だけです。

「自動アップデート」が「毎日」のときは、決めた時刻（最初は3:00）に、新しいバージョンがあれば自分で入れます。最初は「毎日」です。「オフ」にすると、新しいバージョンを知らせるだけになります。電話中やMuseとの会話中は、終わるまで待ってから入れます。

自分で更新できるのは、リリース版のAPKを入れ、キオスクにしてアプリがデバイスオーナーになっているときだけです。自分でビルドしたアプリやデバイスオーナーでないアプリでは、「更新」と「自動アップデート」は押せません。

アプリは、次のことをすべて確かめてから入れます。1つでも合わなければ入れません。

- APKのSHA-256が、リリースの`SHA256SUMS`と一致する。
- APKがこのアプリで、今より新しいバージョンである。
- APKの署名の証明書が、今入っているアプリと同じである。

手動で入れるときは、新しいバージョンのAPKを、同じコマンドで上書きインストールします。ペアリング、設定、部屋の動画、ウィジェットはそのまま残ります。

```sh
adb install -r -g muse-rooms-vX.Y.Z.apk
```

アップデートでセットアップの項目が増えたときは、アップデートのあとに、増えた項目だけを一度表示します。

## v0.1.xから乗り換える

v0.2.0から、アプリIDが`io.github.muserooms`に変わりました（v0.1.xは`jp.nuits.echomuse`）。Androidからは別のアプリに見えるので、v0.1.xは自分でv0.2.0に更新できません。v0.1.xの画面に「新しいバージョン v0.2.0」と出ても、「更新」では入りません。

1. 専用の機械にしている場合は、v0.1.xのまま[kiosk.md](kiosk.md)の「やめる」の手順を行います。
2. v0.1.xをアンインストールします。ペアリング、設定、部屋の動画、ウィジェット、パスコードは引き継がれません。

```sh
adb uninstall jp.nuits.echomuse
```

3. 「APKで入れる」から始めて、v0.2.0を入れます。SDKトークンの登録とペアリングをし直し、専用の機械にする場合は[kiosk.md](kiosk.md)の手順をもう一度行います。

## 自分でビルドしたAPKから乗り換える

署名の違うAPKは、上書きインストールできません。自分でビルドしたAPK（デバッグ用など）からリリースのAPKに乗り換えるときは、先にアンインストールします。アンインストールすると、ペアリング、設定、部屋の動画、ウィジェット、パスコードが消えます。MuseRoomsを専用の機械にしている場合は、[kiosk.md](kiosk.md)の「やめる」の手順を先に行ってください。

```sh
adb uninstall io.github.muserooms
```

そのあと、「APKで入れる」から始めます。

## パスコードを忘れたとき

ADBから消せます。消したあとは、誰でも設定を開けるので、設定からもう一度決めてください。

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a io.github.muserooms.ACTION_RESET_PIN
```
