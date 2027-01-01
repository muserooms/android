# Third-party notices

This lists what this repository itself contains from others. Libraries that Gradle
resolves, including the Muse Gadget SDK from
[muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android), are not
listed; each carries its own license and notices.

## nuitsjp/echo-muse

This repository is based on [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse),
copyright (c) 2026 Atsushi Nakamura, under the [MIT License](../LICENSE).

## Japanese and English "Hey Muse" model

`app/src/main/res/raw/hey_muse_ja_en.pte` is from [nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android)
v0.5.1 (`native/wakeword/models/`), copyright (c) 2026 Atsushi Nakamura, under the [MIT License](../LICENSE), unchanged.
It is used for "Hey Muse" while the device is in Japanese. Its authors describe and credit what it was made with as follows.

The bilingual model uses synthesized speech, with changes to timing, pitch, level, background noise and room acoustics. Training and evaluation use separate speakers or recordings. Original recordings and synthesis tools are not bundled.

- [hexgrad, Kokoro v1.0 (includes Koniwa tnc https://github.com/koniwa/koniwa CC BY 3.0 and SIWIS https://datashare.ed.ac.uk/handle/10283/2353 CC BY 4.0)](https://huggingface.co/hexgrad/Kokoro-82M/tree/f3ff3571791e39611d31c381e3a41a3af07b4987/) — [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0), training, calibration, evaluation
- [Rhasspy Piper, en_US-libritts-high. LibriTTS, Zen et al. https://openslr.org/60/ (CC BY 4.0)](https://huggingface.co/rhasspy/piper-voices/tree/b35e8d70c72a6e090b48d2886a80bce91d8a9593/) — [MIT](https://opensource.org/license/mit), training, calibration, evaluation
  - [en_GB-alba-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_GB/alba/medium/MODEL_CARD) — https://creativecommons.org/licenses/by/4.0/
  - [en_GB-cori-high](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_GB/cori/high/MODEL_CARD) — public domain
  - [en_GB-cori-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_GB/cori/medium/MODEL_CARD) — CC BY 4.0 (Hi-Fi Multi-Speaker English TTS Dataset, NVIDIA Corporation)
  - [en_US-hifi_tts_92-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/hifi_tts_92/medium/MODEL_CARD) — CC BY 4.0 (Hi-Fi Multi-Speaker English TTS Dataset, NVIDIA Corporation)
  - [en_US-joe-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/joe/medium/MODEL_CARD) — CC0
  - [en_US-john-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/john/medium/MODEL_CARD) — public domain
  - [en_US-kathleen-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/kathleen/medium/MODEL_CARD) — CC0
  - [en_US-kristin-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/kristin/medium/MODEL_CARD) — public domain
  - [en_US-libritts-high](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/libritts/high/MODEL_CARD) — CC BY 4.0
  - [en_US-ljspeech-high](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/ljspeech/high/MODEL_CARD) — public domain
  - [en_US-ljspeech-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/ljspeech/medium/MODEL_CARD) — public domain
  - [en_US-mike-medium](https://huggingface.co/rhasspy/piper-voices/blob/b35e8d70c72a6e090b48d2886a80bce91d8a9593/en/en_US/mike/medium/MODEL_CARD) — CC0
  - Hi-Fi Multi-Speaker English TTS, Bakhturina et al., NVIDIA, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), https://openslr.org/109/
  - CSTR Alba, University of Edinburgh, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), https://datashare.ed.ac.uk/handle/10283/3270
  - LibriVox and LJ Speech (public domain), OHF-Voice datasets (CC0).
- [FLEURS, Conneau et al. (2022), Google, Japanese and US English](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/) — [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/), training, calibration, evaluation
- [LibriSpeech, Panayotov et al. (2015), OpenSLR 12, train-clean-100, development and test sets](https://huggingface.co/datasets/openslr/librispeech_asr/tree/71cacbfb7e2354c4226d01e70d77d5fca3d04ba1/) — [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/), training, calibration, evaluation
- [HTS Voice Mei, MMDAgent Project Team, © 2009–2013 Nagoya Institute of Technology, Department of Computer Science](https://pypi.org/project/pyopenjtalk-plus/0.4.1.post11/) — [CC-BY-3.0](https://creativecommons.org/licenses/by/3.0/), evaluation
- [AMI Meeting Corpus, AMI Consortium, single distant microphone (training and test sets)](https://huggingface.co/datasets/edinburghcstr/ami/tree/46f28f2503e2ec48f8867a84eef356c70476beab/) — [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/), training, calibration, evaluation
- [MUSAN (Snyder, Chen & Povey, 2015), Free Sound background noise recordings](https://huggingface.co/datasets/FluidInference/musan/tree/3edcfdf89b56dbe6a395ff29f9c29489e03d1321/noise/free-sound/) — [Public-Domain](https://creativecommons.org/publicdomain/mark/1.0/), training, evaluation
- [J. S. Bach, Prelude in C major BWV 846, performed by Kimiko Ishizaka, Open Well-Tempered Clavier (2015)](https://commons.wikimedia.org/w/index.php?title=File:Kimiko_Ishizaka_-_Bach_-_Well-Tempered_Clavier,_Book_1_-_01_Prelude_No._1_in_C_major,_BWV_846.ogg&oldid=642970982) — [CC0-1.0](https://creativecommons.org/publicdomain/zero/1.0/), evaluation
- [Weekly Radio Address, George W. Bush, White House Archives, 15 August 2008](https://commons.wikimedia.org/w/index.php?title=File:George_W._Bush%27s_weekly_address_(August_15,_2008).oga&oldid=1271374778) — [PD-USGov](https://commons.wikimedia.org/wiki/Template:PD-USGov-POTUS), evaluation
- [Satoshi Fujimoto, tiny-voca-ja v4 (F2 and M2), based on tiny-voca by Muhammed Nazeem (https://huggingface.co/n4ze3m/tiny-voca)](https://huggingface.co/gachimoto/tiny-voca-ja/tree/d80f3834c2be696f6419195d5286b4b6cf0dc25d/) — [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0), training
- [HTS voice tohoku-f01, © 2015 Intelligent Communication Network (Ito-Nose) Laboratory, Tohoku University](https://raw.githubusercontent.com/icn-lab/htsvoice-tohoku-f01/8e3306021db135c265f5eda5f062dc489707ddf8/COPYRIGHT.txt) — [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/), training

## Gradle Wrapper

`gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar` come from
[Gradle](https://github.com/gradle/gradle), Apache License 2.0.

## Google's speech_embedding model

This model turns sound into the numbers the owner's own wake word is recognized from. It is not in the app: the
app fetches it when such a word is added, and checks it. It is Google's [speech_embedding](https://tfhub.dev/google/speech_embedding/1), Apache License 2.0, in the form
[openWakeWord](https://github.com/dscripka/openWakeWord) v0.5.1 publishes (`embedding_model.tflite`). None of
openWakeWord's own models or data, which are for non-commercial use, is used. The training is in
[muserooms/wakeword](https://github.com/muserooms/wakeword), with the licenses of what it uses.

## Muse and Meta's materials

Muse, its name, its icon, its voice, its avatar, the sounds it plays and the scenes and
pictures it makes belong to Meta Platforms, Inc. This app connects to Meta's Muse service;
it is not made or endorsed by Meta.

- Muse's voice, avatar, scenes and pictures reach the device from Muse while it runs.
  None of them is stored in this repository.
- This repository includes these files from Meta. They are copyrighted works of
  Meta Platforms, Inc., and are not covered by the MIT License of this repository:
  - the Muse logo: `app/src/main/res/drawable/ic_wave.png` (the mark on the screen)
  - the app icon: `app/src/main/res/drawable-nodpi/ic_launcher_foreground.webp`, made from a
    picture of Jolly, Muse's character, that Muse made
  - two example room pictures that Muse made, the second with Jolly (the default Muse character) in it:
    `docs/images/room-example-empty.png` and `docs/images/room-example-with-muse.png`
  - the connect and disconnect sounds: `app/src/main/res/raw/earcon_connect.wav` and
    `app/src/main/res/raw/earcon_disconnect.wav`
