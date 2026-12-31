# Device hardware

[日本語](ja/devices.md)

The parts inside each device, for developers. It helps when the screen or the sound is fitted to a model ([Tuning for a model](development.md#tuning-for-a-model)).

**A device being listed here does not mean that MuseRooms runs on it.** For the supported ones, see [roadmap.md](roadmap.md).

## How sure each value is

| Mark | Meaning |
| --- | --- |
| O | The maker's own specifications |
| M | Measured on a device |
| K | Written in published kernels or device settings. Units that were sold may differ |
| U | Teardowns, forums and projects of individuals |

The table without this column mixes sources; take it as a guide. Looked up in December 2026.

## Amazon Echo

### Chips and memory

| Echo | Code name | Main chip | Memory / storage | Source |
| --- | --- | --- | --- | --- |
| Show, 1st gen (2017) | `knight` | Intel Atom x5-Z8350, 4 cores | 2 GB / 8 GB | U |
| Show, 2nd gen (2018) | `bishop` | Intel Atom x5-Z8350, 4 cores | 2 GB / 8 GB | U |
| Show 5, 1st gen (2019) | `checkers` | MediaTek MT8163, 4× Cortex-A53 | 1 GB / 8 GB | M, U |
| Show 5, 2nd gen (2021) | `cronos` | MediaTek MT8163, 4× Cortex-A53 | 1 GB / 8 GB | U |
| Show 5, 3rd gen (2023) | `hypnos` | MediaTek MT8169B, 6 cores | 1 GB / 8 GB | U |
| Show 8, 1st gen (2019) | `crown` | MediaTek MT8163, 4× Cortex-A53 | 2 GB / unknown | U |
| Show 8, 2nd gen (2021) | `athena` | MediaTek MT8183, 8 cores | 2 GB / 8 GB | U |
| Show 8, 3rd gen (2023) | `rhodes` | Amlogic POP1-R, 8 cores | 2 GB / 8 GB | U |
| Show 8, 4th gen (2025) | `madeleine` | AZ3 Pro (part number unknown) | unknown | O |
| Show 10, 3rd gen (2021) | `theia` | MediaTek MT8183 and MT8512 | unknown | U |
| Show 11 (2025) | `electra` | AZ3 Pro (part number unknown) | unknown | O |
| Show 15, 1st gen (2021) | `hoya` | Amlogic Pop1, 4× Cortex-A73 and 4× A53 | 3 GB / 16 GB | O |
| Show 15, 2nd gen (2024) | `cypress` | Amlogic Pop1 | 3 GB / 16 GB | O |
| Show 16 (2026) | unknown | MediaTek (part number unknown) | unknown | U |
| Show 21 (2024) | `sycamore` | Amlogic Pop1 | 4 GB / 16 GB | O |
| Spot (2017) | `rook` | MediaTek MT8163V, 4× Cortex-A53 | 2 GB / 8 GB | U |
| Spot (2024) | `baklava` | MediaTek MT8519, 4× Cortex-A35 | 1 GB / 8 GB | U |

### Screen, camera, Wi-Fi and system

| Echo | Screen | Camera | Wi-Fi | Amazon's system now | LineageOS 18.1 |
| --- | --- | --- | --- | --- | --- |
| Show, 1st gen (2017) | 7 in, 1024x600 | 5 MP | 11ac, BCM43570 | Fire OS 5 | – |
| Show, 2nd gen (2018) | 10.1 in, 1280x800 | 5 MP | 11ac, CYW43570 | Fire OS 5 | – |
| Show 5, 1st gen (2019) | 5.5 in, 960x480 | 1 MP | 11ac, MT7668 | Fire OS 6 | unofficial build |
| Show 5, 2nd gen (2021) | 5.5 in, 960x480 | 2 MP | 11ac, MT7668 | Fire OS 6 | unofficial build |
| Show 5, 3rd gen (2023) | 5.5 in, 960x480 | 2 MP | 11ac | Vega OS | – |
| Show 8, 1st gen (2019) | 8 in, 1280x800 | 1 MP | 11ac, MT7668 | Fire OS 6 | unofficial build |
| Show 8, 2nd gen (2021) | 8 in, 1280x800 | 13 MP | 11ac, MT7663 | Fire OS 7 | unofficial build |
| Show 8, 3rd gen (2023) | 8 in, 1280x800 | 13 MP | 11ac | Fire OS 7 | – |
| Show 8, 4th gen (2025) | 8.7 in, 1340x800 | 13 MP | 6E | Vega OS | – |
| Show 10, 3rd gen (2021) | 10.1 in, 1280x800 | 13 MP | 11ac | Fire OS 7 | – |
| Show 11 (2025) | 11 in, 1920x1200 | 13 MP | 6E | Vega OS | – |
| Show 15, 1st gen (2021) | 15.6 in, 1920x1080 | 5 MP | 11ac | Fire OS 7 | – |
| Show 15, 2nd gen (2024) | 15.6 in, 1920x1080 | 13 MP | 6E, MT7921A | Fire OS 7 | – |
| Show 16 (2026) | 16 in, 1920x1080 | 13 MP | 6E | Fire OS 8 | – |
| Show 21 (2024) | 21.4 in, 1920x1080 | 13 MP | 6E, MT7921A | Fire OS 7 | – |
| Spot (2017) | 2.5 in, 480x480 | 0.3 MP | 11ac, BCM43569 | Fire OS 5 | unofficial build |
| Spot (2024) | 2.83 in, 240x320 | none | 11ac, MT7653 | Vega OS | – |

- MuseRooms needs Android 11 or later, and LineageOS 18.1 is based on Android 11. "–" means that no usable build was found.
- Vega OS is not Android, so Android apps do not run on it.

### Microphones and speaker

Only the models whose chips are known.

| Echo | Microphones | Microphone converter (ADC) | Way to the main chip | Speaker side | Source |
| --- | --- | --- | --- | --- | --- |
| Show, 1st gen (2017) | 8 | TI TLV320ADC3101 ×4 | unknown | Wolfson WM8904G, TI TPA3118 | U |
| Show, 2nd gen (2018) | 8 | TI TLV320ADC3101 | unknown | TI TLV320DAC3203, TPA3118 | U |
| Show 5, 1st gen (2019) | 2 | TI TLV320AIC3101 | through an FPGA, 16 kHz | Realtek RT5616 | M, K |
| Show 5, 2nd gen (2021) | 2 | TI TLV320AIC3101 | through an FPGA, 16 kHz | depends on the board: Realtek RT5616E or RT5616, TI TAS5805M or Analog Devices MAX98396 | K, U |
| Show 8, 1st gen (2019) | 4 | TI TLV320AIC3101 ×2 | through an FPGA, 16 kHz | Realtek RT5616 | K, U |
| Show 8, 2nd gen (2021) | 4 | TI TLV320ADC5140 | straight to the main chip (I2S), 96 kHz | TI TAS5805M | K, U |
| Show 10, 3rd gen (2021) | unknown | TI TLV320ADC5140 | straight to the main chip (I2S), 96 kHz | TI TAS5805M, TAS5825 | K |
| Spot (2017) | 4 | TI TLV320AIC3101 ×2 | through an FPGA, 16 kHz | TI TLV320AIC32x4 | K |
| Spot (2024) | 3 | AKM AK5704 | unknown | Analog Devices MAX98396 | U |

### What this means for the app

- **The sound parts follow the main chip, not the generation.** The MT8163 models (`checkers`, `cronos`, `crown`, `rook`) are all built the same way, the MT8183 models (`athena`, `theia`) in another. The Echo Show 5, 2nd generation, belongs with the Echo Show 5, 1st generation, not with the Echo Show 8, 2nd generation.
- **The MT8163 models record only at 16 kHz.** Opened at another sample rate, the sound is converted by Android. On the Echo Show 5, 1st generation, "Hey Muse" was missed more often in converted sound.
- **On `athena`, recording at 48 kHz in stereo was reported to work well,** while the usual way garbled test tones.
- **LineageOS 18.1 has no echo cancellation that works.** The microphones hear the speaker as it is. The FPGA of the MT8163 models also hands over what is being played, but ordinary apps cannot see that.
- **The amplifier of `athena` is too strong for its speakers.** A volume chosen the way it is on other models comes out too loud.
- **Some models run only 32-bit apps.** `checkers` runs only `armeabi-v7a`, so libraries for 64-bit alone cannot be used.

## Adding a device

- Make a "##" section for each maker, with the same tables. Devices other than Echo go on this page too.
- Give each value its mark, and add the source below. Write "unknown" for what is not known; do not guess.
- Leave out what differs from unit to unit, such as serial numbers and MAC addresses.
- Change the English and the Japanese page in the same commit.

## Sources

- Amazon's specifications: https://developer.amazon.com/docs/device-specs/device-specifications-echo-show.html
- Kernels: [mt8163](https://github.com/amazon-oss/android_kernel_amazon_mt8163/tree/lineage-18.1/arch/arm64/boot/dts/mediatek), [mt8183](https://github.com/amazon-oss/android_kernel_amazon_mt8183/tree/lineage-18.1/arch/arm64/boot/dts/mediatek)
- Device settings of LineageOS: [checkers](https://github.com/amazon-oss/android_device_amazon_checkers), [cronos](https://github.com/amazon-oss/android_device_amazon_cronos), [crown](https://github.com/amazon-oss/android_device_amazon_crown), [rook](https://github.com/amazon-oss/android_device_amazon_rook)
- Notes on microphones and echo: [lineageos-echo-show-camera](https://github.com/jxlarrea/lineageos-echo-show-camera/blob/main/docs/echo-cancellation.md), [lineageos-echo-kiosk-satellite](https://github.com/jxlarrea/lineageos-echo-kiosk-satellite/tree/main/docs)
- Teardowns: [Show, 1st gen](https://www.ifixit.com/Teardown/Amazon+Echo+Show+Teardown/94625), [Show 5, 1st gen](https://www.techinsights.com/blog/unveiling-amazon-echo-show-5), [Show 5, 2nd gen](https://www.briandorey.com/post/echo-show-5-2nd-gen-smart-display-teardown), [Show 5, 3rd gen](https://www.techinsights.com/blog/deep-dive-teardown-amazon-echo-show-5-h97n6s-smart-display), [Show 8, 3rd gen](https://www.techinsights.com/ja/node/57671), [Spot (2024)](https://www.briandorey.com/post/echo-spot-smart-speaker-teardown)
- Code names: [connect-the-dots](https://github.com/gilderchuck/connect-the-dots/wiki), [Amazon device codenames](https://bitbyte.miraheze.org/wiki/Amazon_device_codenames)
