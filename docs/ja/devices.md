# 端末のハードウェア

端末ごとの部品をまとめた、開発者向けの資料です。画面や音を機種に合わせるとき（[機種ごとの調整](development.md#機種ごとの調整)）に使います。

**ここに載っていても、MuseRoomsが動くとは限りません。** 対応する機種は[roadmap.md](roadmap.md)を参照してください。

## 確度

| 印 | 意味 |
| --- | --- |
| O | メーカーの公式の仕様 |
| M | 実機で測った |
| K | 公開されているカーネルや端末の設定に書いてある。売られている個体と違うことがある |
| U | 分解記事、フォーラム、個人のプロジェクトなどの情報 |

確度の列がない表は、出典がまとまっていないため、目安として見てください。調べたのは2026年12月です。

## Amazon Echo

### チップとメモリ

| Echo | コードネーム | メインのチップ | メモリ／ストレージ | 確度 |
| --- | --- | --- | --- | --- |
| Show 第1世代（2017） | `knight` | Intel Atom x5-Z8350、4コア | 2GB／8GB | U |
| Show 第2世代（2018） | `bishop` | Intel Atom x5-Z8350、4コア | 2GB／8GB | U |
| Show 5 第1世代（2019） | `checkers` | MediaTek MT8163、Cortex-A53×4 | 1GB／8GB | M、U |
| Show 5 第2世代（2021） | `cronos` | MediaTek MT8163、Cortex-A53×4 | 1GB／8GB | U |
| Show 5 第3世代（2023） | `hypnos` | MediaTek MT8169B、6コア | 1GB／8GB | U |
| Show 8 第1世代（2019） | `crown` | MediaTek MT8163、Cortex-A53×4 | 2GB／不明 | U |
| Show 8 第2世代（2021） | `athena` | MediaTek MT8183、8コア | 2GB／8GB | U |
| Show 8 第3世代（2023） | `rhodes` | Amlogic POP1-R、8コア | 2GB／8GB | U |
| Show 8 第4世代（2025） | `madeleine` | AZ3 Pro（中身の型番は不明） | 不明 | O |
| Show 10 第3世代（2021） | `theia` | MediaTek MT8183とMT8512 | 不明 | U |
| Show 11（2025） | `electra` | AZ3 Pro（中身の型番は不明） | 不明 | O |
| Show 15 第1世代（2021） | `hoya` | Amlogic Pop1、Cortex-A73×4とA53×4 | 3GB／16GB | O |
| Show 15 第2世代（2024） | `cypress` | Amlogic Pop1 | 3GB／16GB | O |
| Show 16（2026） | 不明 | MediaTek（型番は不明） | 不明 | U |
| Show 21（2024） | `sycamore` | Amlogic Pop1 | 4GB／16GB | O |
| Spot（2017） | `rook` | MediaTek MT8163V、Cortex-A53×4 | 2GB／8GB | U |
| Spot（2024） | `baklava` | MediaTek MT8519、Cortex-A35×4 | 1GB／8GB | U |

### 画面、カメラ、Wi-Fi、OS

| Echo | 画面 | カメラ | Wi-Fi | Amazonの今のOS | LineageOS 18.1 |
| --- | --- | --- | --- | --- | --- |
| Show 第1世代（2017） | 7型、1024x600 | 5MP | 11ac、BCM43570 | Fire OS 5 | – |
| Show 第2世代（2018） | 10.1型、1280x800 | 5MP | 11ac、CYW43570 | Fire OS 5 | – |
| Show 5 第1世代（2019） | 5.5型、960x480 | 1MP | 11ac、MT7668 | Fire OS 6 | 非公式のビルドあり |
| Show 5 第2世代（2021） | 5.5型、960x480 | 2MP | 11ac、MT7668 | Fire OS 6 | 非公式のビルドあり |
| Show 5 第3世代（2023） | 5.5型、960x480 | 2MP | 11ac | Vega OS | – |
| Show 8 第1世代（2019） | 8型、1280x800 | 1MP | 11ac、MT7668 | Fire OS 6 | 非公式のビルドあり |
| Show 8 第2世代（2021） | 8型、1280x800 | 13MP | 11ac、MT7663 | Fire OS 7 | 非公式のビルドあり |
| Show 8 第3世代（2023） | 8型、1280x800 | 13MP | 11ac | Fire OS 7 | – |
| Show 8 第4世代（2025） | 8.7型、1340x800 | 13MP | 6E | Vega OS | – |
| Show 10 第3世代（2021） | 10.1型、1280x800 | 13MP | 11ac | Fire OS 7 | – |
| Show 11（2025） | 11型、1920x1200 | 13MP | 6E | Vega OS | – |
| Show 15 第1世代（2021） | 15.6型、1920x1080 | 5MP | 11ac | Fire OS 7 | – |
| Show 15 第2世代（2024） | 15.6型、1920x1080 | 13MP | 6E、MT7921A | Fire OS 7 | – |
| Show 16（2026） | 16型、1920x1080 | 13MP | 6E | Fire OS 8 | – |
| Show 21（2024） | 21.4型、1920x1080 | 13MP | 6E、MT7921A | Fire OS 7 | – |
| Spot（2017） | 2.5型、480x480 | 0.3MP | 11ac、BCM43569 | Fire OS 5 | 非公式のビルドあり |
| Spot（2024） | 2.83型、240x320 | なし | 11ac、MT7653 | Vega OS | – |

- MuseRoomsにはAndroid 11以降が必要です。LineageOS 18.1は、Android 11がもとになっています。「–」は、使えるビルドが見つからない機種です。
- Vega OSはAndroidではないため、Androidのアプリは動きません。

### マイクとスピーカー

チップが分かった機種だけを載せます。

| Echo | マイクの数 | マイクのADC | メインのチップまで | スピーカー側 | 確度 |
| --- | --- | --- | --- | --- | --- |
| Show 第1世代（2017） | 8 | TI TLV320ADC3101×4 | 不明 | Wolfson WM8904G、TI TPA3118 | U |
| Show 第2世代（2018） | 8 | TI TLV320ADC3101 | 不明 | TI TLV320DAC3203、TPA3118 | U |
| Show 5 第1世代（2019） | 2 | TI TLV320AIC3101 | FPGAを通る。16kHz | Realtek RT5616 | M、K |
| Show 5 第2世代（2021） | 2 | TI TLV320AIC3101 | FPGAを通る。16kHz | 基板による。Realtek RT5616EかRT5616、TI TAS5805M、Analog Devices MAX98396 | K、U |
| Show 8 第1世代（2019） | 4 | TI TLV320AIC3101×2 | FPGAを通る。16kHz | Realtek RT5616 | K、U |
| Show 8 第2世代（2021） | 4 | TI TLV320ADC5140 | メインのチップに直接（I2S）。96kHz | TI TAS5805M | K、U |
| Show 10 第3世代（2021） | 不明 | TI TLV320ADC5140 | メインのチップに直接（I2S）。96kHz | TI TAS5805M、TAS5825 | K |
| Spot（2017） | 4 | TI TLV320AIC3101×2 | FPGAを通る。16kHz | TI TLV320AIC32x4 | K |
| Spot（2024） | 3 | AKM AK5704 | 不明 | Analog Devices MAX98396 | U |

### アプリへの影響

- **音の部品は、世代ではなくメインのチップで分かれます。** MT8163の機種（`checkers`、`cronos`、`crown`、`rook`）は、どれも同じ構成です。MT8183の機種（`athena`、`theia`）は別の構成です。Echo Show 5の第2世代は、Echo Show 8の第2世代ではなく、Echo Show 5の第1世代と同じ仲間です。
- **MT8163の機種は、16kHzでしか録音できません。** ほかのサンプリングレートで開くと、Androidが変換した音になります。Echo Show 5の第1世代では、変換した音で「Hey Muse」を逃しやすくなりました。
- **`athena`では、48kHzのステレオで正常に録音できたという報告があります。** 標準の方法では、試験音が崩れました。
- **LineageOS 18.1には、使えるエコー除去がありません。** マイクには、スピーカーの音がそのまま入ります。MT8163の機種のFPGAは再生中の音も渡しますが、ふつうのアプリからは見えません。
- **`athena`のアンプは、スピーカーに対して強すぎます。** ほかの機種と同じ考え方で音量を決めると、大きくなりすぎます。
- **アプリが32ビットだけの機種があります。** `checkers`は`armeabi-v7a`しか動きません。64ビットだけのライブラリは使えません。

## 端末を足すとき

- メーカーごとに「##」の節を作り、同じ表を置きます。Echo以外の端末も、このページに足します。
- 値には確度を付け、出典を下に書きます。分からない値は「不明」と書き、推測で埋めません。
- シリアル番号やMACアドレスなど、1台ごとに違う情報は書きません。
- 英語版と日本語版を、同じコミットで直します。

## 出典

- Amazonの仕様：https://developer.amazon.com/docs/device-specs/device-specifications-echo-show.html
- カーネル：[mt8163](https://github.com/amazon-oss/android_kernel_amazon_mt8163/tree/lineage-18.1/arch/arm64/boot/dts/mediatek)、[mt8183](https://github.com/amazon-oss/android_kernel_amazon_mt8183/tree/lineage-18.1/arch/arm64/boot/dts/mediatek)
- LineageOSの端末の設定：[checkers](https://github.com/amazon-oss/android_device_amazon_checkers)、[cronos](https://github.com/amazon-oss/android_device_amazon_cronos)、[crown](https://github.com/amazon-oss/android_device_amazon_crown)、[rook](https://github.com/amazon-oss/android_device_amazon_rook)
- マイクとエコーの記録：[lineageos-echo-show-camera](https://github.com/jxlarrea/lineageos-echo-show-camera/blob/main/docs/echo-cancellation.md)、[lineageos-echo-kiosk-satellite](https://github.com/jxlarrea/lineageos-echo-kiosk-satellite/tree/main/docs)
- 分解記事：[Show 第1世代](https://www.ifixit.com/Teardown/Amazon+Echo+Show+Teardown/94625)、[Show 5 第1世代](https://www.techinsights.com/blog/unveiling-amazon-echo-show-5)、[Show 5 第2世代](https://www.briandorey.com/post/echo-show-5-2nd-gen-smart-display-teardown)、[Show 5 第3世代](https://www.techinsights.com/blog/deep-dive-teardown-amazon-echo-show-5-h97n6s-smart-display)、[Show 8 第3世代](https://www.techinsights.com/ja/node/57671)、[Spot（2024）](https://www.briandorey.com/post/echo-spot-smart-speaker-teardown)
- コードネーム：[connect-the-dots](https://github.com/gilderchuck/connect-the-dots/wiki)、[Amazon device codenames](https://bitbyte.miraheze.org/wiki/Amazon_device_codenames)
