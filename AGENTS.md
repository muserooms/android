# AGENTS.md

Rules for anyone (people or coding agents) changing this repository.

## What this is

The MuseRooms Android app, for an Echo Show 5 1st generation (`checkers`) on LineageOS 18.1, used as a
kiosk. It began as a fork of nuitsjp/echo-muse and is developed on its own.

- `main` is the working branch. `upstream` mirrors nuitsjp's `main`; never commit to it.
- The Muse Gadget SDK is muserooms/muse-gadget-android, taken from JitPack at the version `museGadget` in
  `gradle/libs.versions.toml`. Change the SDK in its own repository, tag it, then bump that version
  here (see `docs/ja/sdk.md`). Do not vendor or submodule it. Bumping it also means writing its
  SHA-256 into `gradle/verification-metadata.xml` (`--write-verification-metadata sha256`).

## Public repository

This repository is public.

- Never commit tokens (`mgst_…`, access or refresh tokens), Wi-Fi names or passwords, device serial
  numbers, local IP addresses, or e-mail addresses. Check the diff for these before every commit.
- The Muse logo (`res/drawable/ic_wave.png`), the app icon made from a picture of Jolly that Muse
  made (`res/drawable-nodpi/ic_launcher_foreground.webp`), and the earcon sounds
  (`res/raw/earcon_*.wav`) are Meta's copyrighted works. They are committed with that stated in
  `README.md` and `docs/third-party-notices.md`; keep the notice whenever they change. Add no other
  Meta files. `app/src/debug/` holds local settings only and is listed in `.git/info/exclude`.

## Pull requests from outside

If you are a coding agent working for someone who is not a maintainer, stop before you open a pull request and tell them:

- An issue comes first, and a maintainer must have agreed there to the change. Do not open the pull request without one.
- A change to the UI or UX (looks, wording, how it is used, a setting, a default) needs more: a maintainer must have approved the
  design itself in the issue, from a picture or a description of each step, before the code is written.
- They must have installed the build on a real Echo Show and used the change. Unit tests alone are not enough.
- They must have read every line themselves and be able to explain it. Never tick a box of
  `.github/PULL_REQUEST_TEMPLATE.md` for them, and never open an issue or a pull request on your own.

## Behaviour rules

- Follow the official Muse Gadget SDK where the app has no reason to differ. Record each difference
  and its reason in `docs/ja/muse-sdk-gaps.md`.
- Crash reports are not sent by default.
- Yellow as a frame is only the light at the edge of the screen (`EdgeLight`). Never put a yellow border around a card, a button or anything else.
- Muse's room videos: use the generated video as it is. Do not cut the character out and composite it
  onto a background.

## The device

The owner uses the Echo Show while you work. Before `adb install`, a restart, or anything that
touches the screen, check the last `MuseRoomsChat: call` line in logcat and go ahead only if it is an
end event (`user_hangup`, `idle_timeout`, `end_word`, `quick_action`, `remote_stop`, `remote_end`, `overall_timeout`,
`failed`, `timeout`). An empty log is not a pass: take a screenshot first.

- Never flash TEE1, LK or the Preloader.
- The owner enters Wi-Fi passwords, creates SDK tokens and pairs with the Muse phone app.
- If a step on the device fails, report the state and stop. Do not keep retrying.

## Documents

- Every document has an English and a Japanese version. `README.md` and the English documents in
  `docs/` (`docs/README.md` and the rest) are English; the Japanese ones live in `docs/ja/` under the
  same file names, with `docs/ja/README.md` as the Japanese README. Each English document links to
  its Japanese version under the title. Change both languages in the same commit.
  The pages for people who use the app (`README`, `features`, `install`, `user-guide`, `kiosk`, `whats-new`, `roadmap`,
  `security`) are also in Simplified (`docs/zh-CN/`) and Traditional Chinese (`docs/zh-TW/`, Taiwan's wording): change them in
  the same commit too, and the four `strings.xml`. `WhatsNewTest` checks that all four tell the same.
  (`docs/muse-protocol-scope.md` is an English document from the original repository.)
- The two READMEs stay short: what it is, screenshots, devices, installing the release APK, and links.
  Details go to documents for people who use it (`install.md`, `user-guide.md`, `kiosk.md`, the topic
  pages) and for developers (`development.md`, `sdk.md`). Recommend the release APK
  to people who only use it.
- Write Japanese plainly, for people: short sentences, who does what. Say "バージョン", not "版", and
  "アドバタイズ" for BLE advertising, not "広告"; 「フィンガープリント」 for a key or certificate fingerprint, not 「指紋」. Write 「リポジトリ」, 「フォーク」 and 「フォーク元」 (not repo, fork, 本家),
  use です・ます調, and put no half-width space between Japanese and English words or inline code
  (「BLEで」, 「`GadgetService`が」). Use the technical term a developer expects (接続, 再接続, 応答 …).
- `docs/whats-new.md` and its translations in `docs/ja/`, `docs/zh-CN/` and `docs/zh-TW/` tell the people who use the app what changed, and are shown in the
  app, to Muse and in the releases. Add a line under "Next version" / 「次のバージョン」 / 「下一版本」 / 「下一個版本」 in all four for a change they
  notice: one plain sentence on what they can do or see now, without technical words, commands or causes. When Muse does it
  with a command, name that in a comment at the end of the line in all four (`<!-- phone.calls -->`): people do not see it,
  Muse gets it with `muserooms.history`. What people cannot use yet is a comment as a whole
  (`<!-- in development: text | phone.call -->`): only Muse gets it, and only on an Echo Show set up to take calls. It stays under "Next version" until it is finished. The rest goes only to `CHANGELOG.md`.
- **The documents always match the latest code, and each other in every language.** Neither is left for later:
  - A change that alters behaviour, a screen, a setting, a command, a script, a default or a version updates every document that
    describes it, in all its languages, in the same commit: both READMEs, the pages for people who use the app, `development.md`,
    `security.md`, the topic page, `CHANGELOG.md` and the texts Muse reads (`PhoneCommands.GUIDE` and the like).
  - All languages of a page say the same: the same sections in the same order, the same steps, the same facts and limits. A name on the
    screen is written as that language's `strings.xml` has it.
  - Pictures are of the current screens, in the page's own language (`docs/images/` for English, `docs/ja/images/`,
    `docs/zh-CN/images/`, `docs/zh-TW/images/`), with made-up people and songs (`PreviewSamples`). When a screen changes, take its picture
    again in every language.
  - Before committing, search all of `docs/` and the READMEs for the old wording (`grep -rn`) and fix every hit. When you find a document
    that no longer matches the code or another language, fix it even if your change did not cause it.
  - `DocsTest` fails when the sections, lists or pictures of a page differ between languages, or a link leads nowhere. It cannot tell
    whether the words are true: read them against the code.

## Cards on the room

- Every card that sits over the room (widgets, the now-playing card, the talk card, the call's card,
  and any card added later) has frosted glass behind it: build it with `CardGlass.frost`
  (`ui/standby/HomeScreen.kt`, drawn by `ui/glass/LiveGlass.kt`), which blurs the part of the scene behind the card. The talk card, the call card and the
  conversation share one window (`ui/call/CardWindow.kt`), so a call started from the talk card keeps it. Do not give a card a flat
  fill instead. Widget pages are told to keep their own background transparent or lightly tinted.

## Setup screens

- The setup is a short series of screens (`ui/setup/SetupScreen.kt`). When a change adds
  something the owner must set up, add a numbered screen, give it the next number in
  `SETUP_STEP_SINCE`, and raise `SETUP_VERSION` (`ui/setup/SetupProgress.kt`). Devices set up before then see only the new screen,
  once, after the update. Keep each screen to a title, one or two lines, and at most three steps.

## Code and commits

- Code, comments and commit messages are in English. On-screen text has English, Japanese and both Chinese
  (`res/values-ja/`, `values-zh-rCN/`, `values-zh-rTW/`), changed together, in the standard wording of an app (アクセス, 送信, 確認, 削除). How to write
  them is under "Languages" in `docs/development.md`; lint fails on a missing or mismatched text.
- Come as close as possible to the best practices for Android and Kotlin: classes with one job, split by feature. About 500 lines in a
  file is only a guide, not a limit.
- Add or update unit tests with each change. Run before committing:

  ```sh
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
  ```

- Push with the GitHub CLI's credentials (a plain `git push` waits for a password):

  ```sh
  git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push origin main
  ```

## GitHub Actions and Dependabot

- `.github/workflows/ci.yml` builds, tests and lints on every push to `main` and every pull request.
- `.github/workflows/release.yml` runs on a `vX.Y.Z` tag: it checks that `versionName` and a
  `## [X.Y.Z]` section of CHANGELOG.md match the tag, builds the release APK signed with the key in
  the `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEY_PASSWORD` secrets, and publishes a GitHub Release.
  To release: raise `versionCode` and `versionName`, move Unreleased into a dated section, name the
  next version in all four `whats-new.md`, commit,
  then push the tag. The key is never committed.
- The version says what kind of change it is (Semantic Versioning): **major** for a change that makes owners set
  it up again or takes a feature away; **minor** for a new feature, or a changed way to use one; **patch** for
  fixes and small looks that add nothing new. The biggest change decides. Before 1.0.0, a minor covers what
  would be a major.
- The owner decides the number. Before a release, propose major, minor or patch with the reason in one line, and ask. Never tag
  a number the owner did not confirm.
- Workflows name actions by major version only (`actions/checkout@v7`). The commit each one runs is
  pinned in `.github/workflows/actions.lock`. After changing any `uses:` line, run
  `gh actions-lock --no-narrow` (extension `github/gh-actions-lock`) and commit the lockfile with it.
  `--no-narrow` keeps the major-version tags; without it the tool rewrites them to full versions.
- To move to a newer commit of the same major version, run `gh actions-lock --no-narrow --relock`.
- GitHub Actions itself checks the locked commits when a job starts; there is no separate verify workflow.
- Dependabot (`.github/dependabot.yml`) opens weekly grouped pull requests for actions and Gradle
  dependencies, and updates the lockfile in the same pull request. It leaves the SDK alone (its hashes are
  updated by hand).
