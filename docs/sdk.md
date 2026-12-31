# The muse-gadget-android we use

[日本語](ja/sdk.md)

For Muse's gadget SDK, the app uses [muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android) (MIT license). It is a fork of [nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android), made into an SDK that can be used on its own.

For the SDK itself, see the documents in the SDK's repository.

| Document | Contents |
| --- | --- |
| [README](https://github.com/muserooms/muse-gadget-android/blob/main/README.md) | Overview, getting started |
| [guide.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/guide.md) | How to use it |
| [protocol-spec.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/protocol-spec.md) | A summary of Meta's official specification |
| [conformance.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/conformance.md) | How closely the SDK matches the official one |
| [fork-changes.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/fork-changes.md) | Changes from the upstream repository, renamed items, how to bring in new versions of the upstream repository |

Where this app differs from the official one is listed in [muse-sdk-gaps.md](muse-sdk-gaps.md).

## How this app uses the SDK

The SDK's `GadgetService` handles the connection to Muse. The app passes its policies in `ServicePolicy`. It passes these 3 policies.

- Do not wake a suspended VM. Wake it only to start a conversation or to send a notice
- Do not connect to a VM with `vm_state: SUSPENDED`
- Wait while there is no network

The app calls `retryNow()` when Wi-Fi comes back, when pairing completes and when it has woken the VM for a notice. It calls `reconnect()` when the "can't reach Muse" message is tapped and when it sends a conversation end that could not be sent before.

As the owner's data, the app passes the room scene (`room`), widgets (`widgets`), notices (`notices.json`) and the history of the iPhone's notifications and calls (`phone_notices.sealed`) to `GadgetStateStore`. These are deleted when the pairing is gone.

The app does not use the crash report feature. By default, nothing is sent.

## Getting the SDK

The SDK is taken from [JitPack](https://jitpack.io/#muserooms/muse-gadget-android). A normal build gets it, so nothing else needs to be prepared.

The version used is in `museGadget` in [gradle/libs.versions.toml](../gradle/libs.versions.toml) (for example `v0.10.2`). [settings.gradle.kts](../settings.gradle.kts) limits what is taken from JitPack to `com.github.muserooms.muse-gadget-android` only. The SDK version that `muserooms.health` returns to Muse (`sdk_version`) is this value too.

## Raising the SDK version

1. In the SDK's repository, commit to `main`, add a `vX.Y.Z` tag, and push.
2. Open `https://jitpack.io/api/builds/com.github.muserooms/muse-gadget-android/vX.Y.Z` and wait until it shows `"status" : "ok"`. The build starts the first time this URL is opened.
3. In this app's `gradle/libs.versions.toml`, change `museGadget` to the new tag.
4. Write the SHA-256 of the SDK files into [gradle/verification-metadata.xml](../gradle/verification-metadata.xml), then run the build and the tests. Delete the `<component>` entries for the old version.

```sh
./gradlew --write-verification-metadata sha256 :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

If you do not write them, the build stops with "Dependency verification failed". Dependabot does not raise the SDK version (it is excluded in `.github/dependabot.yml`).

## Building with a local SDK

When you change the SDK and want to try it in the app, you can build from an SDK checkout on your machine instead of JitPack. Set the SDK's folder in `local.properties`.

```properties
museGadgetSdkDir=../muse-gadget-android
```

For a single build, `./gradlew -PmuseGadgetSdkDir=../muse-gadget-android :app:assembleDebug` does the same. If the build starts with "Using the Muse gadget SDK from …", the local SDK is in use. Delete the line you added to go back to JitPack.

The SDK checkout also needs its own `local.properties` (the Android SDK path). Create it with the same content as the app's.
