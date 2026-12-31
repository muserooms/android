# Third-party notices

This lists what this repository itself contains from others. Libraries that Gradle
resolves, including the Muse Gadget SDK from
[muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android), are not
listed; each carries its own license and notices.

## nuitsjp/echo-muse

This repository is a fork of [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse),
copyright (c) 2026 Atsushi Nakamura, under the [MIT License](../LICENSE).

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
