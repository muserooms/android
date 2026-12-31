# Scope of the Gadget SDK used by MuseRooms

Tracking specification changes in Meta's `muse-gadget-sdk`, verifying interoperability with the official test vectors and Python implementation, and building `libmuse_opus.so` / `libmuse_wakeword.so` are all handled in the [`muserooms/muse-gadget-android`](https://github.com/muserooms/muse-gadget-android) repository.
In `settings.gradle.kts`, the app declares a JitPack repository restricted to the `com.github.muserooms.muse-gadget-android` group. It pulls in `media-rtc` (which transitively includes `core`) and `wakeword` at the version `museGadget` in `gradle/libs.versions.toml`.

## Scope

- MuseRooms uses the public API of `muse-gadget-android` for communication and authentication (Noise XX, Protobuf, BLE Community Pairing v5, VM selection, Device API, Link, and crash report submission), voice and video calls (24 kHz PCM, Opus, ICE-lite STUN, SRTP/SRTCP, and MediaCodec H.264 decoding), avatar sync, sound effect playback (`sound.play`), and wake-word inference.
- Reading the chat's messages is limited to a conversation: while one is open, the app subscribes to its chat (`/chat/subscribe`, over the control link) and shows what Muse writes there in the captions. It does not keep or log the text, and it does not read older messages.
- General-purpose remote device control, Wi-Fi configuration, and firmware for other models are out of scope. MuseRooms exposes `muserooms.health` (including `sdk_version`, which returns the `muse-gadget-android` tag in use), `display.card`, `sound.play`, `device.guide`, and the device control commands below. `device.health` was renamed to `muserooms.health` because `device.*` is a prefix reserved by the SDK.
- `SavedPairing` requires the `pairing_id` field. Old-format `pairing.json` files without `pairing_id` are not loaded, so re-pairing is required after updating.

## Playing sound effects and notification sounds (`sound.play`)

The `sound.play` command is exposed through `AndroidSoundPlayer` and `LinkSession.soundPlayCommand` in `muse-gadget-android`.

- It fetches an MP3 file from the Muse VM via `/fs/raw/` and plays it (up to 512 KiB and 30 seconds).
- Only one sound can play at a time; overlapping requests during playback return `busy`. When a voice call starts, the control connection ends, the device is unpaired, or the service stops, `AndroidSoundPlayer.close()` stops playback and releases resources.

## Media playback

When MuseRooms is allowed under "Notification access" in LineageOS, it can control the active MediaSession that Android gives the highest priority. Notification content is not used.

- `media.play`, `media.pause`, `media.next`, and `media.previous` ask the player to play, pause, skip to the next track, and return to the previous track. `sent` indicates that the action was sent.
- `media.now_playing` returns the playback state and the track title and artist name provided by the player.

None of these commands take arguments. If there is no active session, they return an error without launching an app.

## iPhone notifications (`phone.notifications`)

When the device set for the phone switch is an iPhone, MuseRooms receives its notifications and calls over ANCS and keeps a history on the device (7 days, up to 500).

- `phone.notifications` returns the newest entries first: the time, minutes ago, the app's name and bundle ID, the ANCS category, the title, the subtitle and the message. `limit` (optional, 20 by default, at most 200) sets how many. Calls are left out, also those of other apps, told by the category or by words such as "missed call"; they are in `phone.calls`.
- Unless the owner allowed it from now on, the Echo Show first asks them on screen ("Deny", "Allow once" or "Always allow"; they can also answer by voice) and waits up to 40 seconds. It returns `declined` or `no_answer` when it gets no yes.

## iPhone calls (`phone.calls`)

- `phone.calls` returns calls newest first, with `total` for how many match: `time`, `minutes_ago`, `kind` (`answered`, `missed`, `outgoing` or `unknown`), `name` and `number` when known, `app` for a call in another app, and for a recent talk `talk_seconds` and `talked_on`. `kind`, `query` (a part of the name, or at least 4 digits of the number) and `limit` (20 by default, at most 100) are optional.
- It joins the iPhone's own list, copied when it connects, with the calls the Echo Show kept. It asks the owner as `phone.notifications` does, with its own "Always allow".

## Phone calls (`phone.call`)

- `phone.call` calls `to` (required), a name or a phone number, through the iPhone. The device looks the name up itself. With one match it shows the call card and asks the owner every time; a yes said aloud counts too. The answer is `result: calling`, without the name or number found. With several matches nobody is called: once the owner allows access to the contacts, the answer is `result: choose` with `people` (`name`, `number`, `kind`), and Muse calls it again with the number of the one the owner means.
- Errors: `declined`, `no_answer` (40 s), `not_found`, `ambiguous` (more than 8 numbers match), `unsupported` (emergency numbers), and `unavailable` when the device is not set up for calls, the iPhone is not connected, or the owner is on the phone.
- `phone.hang_up` ends the call that goes on or is being made, or declines one that rings, without asking the owner. The answer is `result: ended` or `declined`. Errors: `not_found` (no call), `failed` (still there after 4 s) and `unavailable`.

## iPhone contacts (`phone.contacts`)

- `phone.contacts` finds people in the iPhone's contacts by `query` (required): a part of the name or of its reading, or at least 4 digits of the number. It returns `count` and up to 10 `contacts` with `name`, `reading` when there is one, and `numbers` (`number` and `kind`: `mobile`, `home`, `work` or `other`).
- It asks the owner as `phone.notifications` does, with its own "Always allow". It returns `unavailable` on a device without the contacts.

## Whether the owner is nearby (`phone.nearby`)

- `phone.nearby` returns `owner`, going by their iPhone: `beside`, `near`, `farther`, `away` (not connected) or `unknown` (connected, but the signal cannot be read). The first three come with `distance`, in words, and `signal_dbm`; the others with a `note`. It reads the strength (RSSI) of a BLE link kept for this 5 times in about 4 seconds and takes the median, with -50 and -72 dBm as the edges (`Nearness`).
- It asks the owner as `phone.notifications` does, with its own "Always allow". It returns `unavailable` when no phone is set.
- Muse is told that it can use this as a hint in a conversation, and before `sound.speak` and `muserooms.call` on its own. Whether it speaks only when the owner is near is left to Muse and the owner.

## The light, and the log of the last day (`light.now`, `light.log`, `phone.nearby_log`)

- `light.now` measures `light_lux` and `screen_percent`. What could not be read is null.
- `light.log` returns the same every 10 minutes over the last 24 hours, and `phone.nearby_log` the `owner` and `signal_dbm` of `phone.nearby`, each as `csv` with its `count`. Both return only `logging: false` when the owner turned the log off (`Sensors`, `SensorLog`).
- They ask the owner as `phone.notifications` does. The light has an "Always allow" of its own (`MuseReads.LIGHT`); `phone.nearby_log` shares the one of `phone.nearby`. The log is written without asking: it stays on the device, encrypted.

## Call recordings (`phone.recording`)

- `phone.recording` sends the recording of a phone call to the chat that is selected on the device. `call` (optional) is 1 for the latest call, up to 5. Each part of up to 8 minutes is one `POST /chat/stream` with a text item and a file item (`audio/ogg`, Opus). The answer has `result: sent`, `time`, `seconds` and `files`.
- It asks the owner as `phone.notifications` does, with its own "Always allow". It returns `not_found` when no call is recorded, and `unavailable` on a device not set up for calls.
- `phone.delete_recording` deletes a recording (`call`, 1 to 5) or all of them (`all`) on the device. The answer has `deleted` and `left`.
- `phone.auto_record` sets whether every call is recorded (`on`, required). `true` waits up to 40 s for a press on the screen. Errors: `declined`, `no_answer`, `busy`.
- The protocol has no way to delete a file that was sent to the chat. The message asks Muse to delete the recording after the work.
- That the chat accepts such a file from a device, and that Muse can listen to it, is not verified yet (December 29, 2026).

## Volume and screen brightness

Both commands take an integer from 0 to 100 in `percent`.

- `audio.set_volume` rounds the media volume to the nearest available step and returns the resulting volume. 0 mutes the audio.
- `display.set_brightness` switches brightness for the entire device to manual. 0 represents the minimum brightness. While night dimming is active, the dimmed display takes precedence except during calls.

## Permissions required for actions and responses to Muse

MuseRooms checks the Android permission state each time it runs a command. `MODIFY_AUDIO_SETTINGS`, used to change the volume, is a normal permission and requires no additional user action. Brightness access is checked with [Settings.System.canWrite](https://developer.android.com/reference/android/provider/Settings.System#canWrite(android.content.Context)), and music app control with [NotificationManager.isNotificationListenerAccessGranted](https://developer.android.com/reference/android/app/NotificationManager#isNotificationListenerAccessGranted(android.content.ComponentName)).

1. Muse requests an action with `link.invoke`. If permission has already been granted, MuseRooms returns the execution result.
2. If permission has not been granted and MuseRooms is in the foreground, it opens "Modify system settings" or "Notification access" for the target app. If the screen cannot be opened, or MuseRooms is in the background, the action is not held as pending and the reason is returned.
3. As soon as the settings screen opens, MuseRooms returns one `link.result` with the same ID as the original request. It uses `CommandFailure` to set `ok: false`, with a message in `error` that names the required permission and asks Muse to guide the user to grant it and return. The code `permission_required` stays on the device, for its logs. `device.guide` also instructs Muse not to repeat the action. The device cannot guarantee whether or when Muse will speak this guidance.
4. [CommandPermissions.kt](../app/src/main/java/io/github/muserooms/ask/CommandPermissions.kt) holds a single pending action in memory: the action name, requested brightness value, pairing identifier, and start time. While an action is pending, the same command or another permission request fails with the code `permission_pending` and a message telling Muse to wait, and does not overwrite the earlier request.
5. When the app is in front again, [CommandSettings](../app/src/main/java/io/github/muserooms/ui/settings/CommandSettings.kt) takes the pending action exactly once. It runs the action if no more than 2 minutes have passed, the same pairing is still active, and permission has been granted. If permission was not granted or the time limit has expired, the action is canceled. Pending actions also do not survive termination of the app process. The result is shown on the device for 5 seconds, and no second result is sent to Muse.

### SDK findings

Commit `31cc6f6c244970e3c8ab7bbda42af8a4b1375822` of Meta's `muse-gadget-sdk` was reviewed on December 20, 2026.

- Under the [device description specification](https://github.com/meta/muse-gadget-sdk/blob/31cc6f6c244970e3c8ab7bbda42af8a4b1375822/protocols/DEVICE.md#L138-L150), a device can register a description for each command and provide usage guidance common to multiple actions in `device.guide`. The Android permission state is determined on the device.
- [Command handling in the Linux version](https://github.com/meta/muse-gadget-sdk/blob/31cc6f6c244970e3c8ab7bbda42af8a4b1375822/linux/src/musegadget/link_client.py#L921-L982) returns a result corresponding to the request ID. The [official example that handles approval](https://github.com/meta/muse-gadget-sdk/blob/31cc6f6c244970e3c8ab7bbda42af8a4b1375822/linux/examples/command_guard/README.md#L157-L168) does not define a procedure for pausing a running command for user approval and then resuming it. MuseRooms therefore completes the protocol request when the settings screen opens and manages the action after the user returns on the device side. The 2-minute time limit is MuseRooms's own setting.
- [send_chat](https://github.com/meta/muse-gadget-sdk/blob/31cc6f6c244970e3c8ab7bbda42af8a4b1375822/linux/src/musegadget/link_client.py#L427-L451) starts a new conversation turn from the device as a user message. With `output_modality="voice"`, the spoken reply can be retrieved through [stream_tts](https://github.com/meta/muse-gadget-sdk/blob/31cc6f6c244970e3c8ab7bbda42af8a4b1375822/linux/src/musegadget/link_client.py#L722-L735). No public mechanism was found for inserting a permission result into an ongoing real-time call and instructing Muse to speak. Chat messages are not used for permission guidance.

### Scope of on-device verification

Command handling was invoked from a test Android Instrumentation on an Echo Show 5 (2nd generation) running LineageOS 18.1 (Android 11). For both brightness changes and skipping to the next track, the following were verified: navigation to the relevant settings screen, suppression of duplicate requests, execution after permission was granted, cancellation when returning without permission, and display of the result. Returning again from another screen did not repeat the track skip.

During verification, permission states were switched with ADB shell commands, and a silent test MediaSession was used for track skipping. Actual voice requests, speech from Muse, and combinations with specific music apps have not been verified.

## Recovery guidance when the VM is suspended

- MuseRooms prompts the user to sign in to [muse.ai](https://muse.ai/) only when the target VM returns `vm_state=SUSPENDED`. A timeout or HTTP 502 alone is not treated as suspension. Accessing the website is not guaranteed to resume the VM.
- If HTTP 502, 503, or 504 is returned while connecting, MuseRooms attempts `POST /vm/wake` with the device token. The [official SDK change history](https://github.com/meta/muse-gadget-sdk/commit/781785734a5991f3ce74875c4de51aef50c6d888) states that the server rejects this request. [Issue #701](https://github.com/meta/muse-gadget-sdk/issues/701) reports a case in which reconnection succeeded after opening the official website.
- When control connection registration with the same VM succeeds, the guidance is cleared and the device returns to standby. No chat message is sent and no audio is played on recovery. An earlier suspension notice is not carried over when the device is unpaired, the pairing is switched, or the target VM changes.

## Communication constraints

The following constraints are implemented in `MuseTrustManager`, `MuseApi`, and `GadgetStateStore` (`refresh` / `wake`) in `muse-gadget-android`.

- The certificates and public keys in the path validated by Android are checked by SHA-256, and compromised roots are rejected. A root is not additionally rejected solely because it has been retired from the official PEM.
- Token-bearing API and WebSocket (`/v1/noise`) requests follow only same-origin redirects, up to 5 times. Refresh POST requests follow only 307 and 308. Proxy-Authorization is removed when a request is redirected. Refreshes are serialized, and the saved token is checked again. If the refresh record cannot be saved, the request is not sent. If a failure occurs before transmission of the request headers begins, the request can be retried immediately. If, after transmission begins, no response arrives, the response cannot be parsed, saving after the refresh fails, or a 5xx other than 503 is returned, the same token is not resent within the process for 300 seconds. If the request was not sent or 503 is returned, only the refresh record created for that attempt is deleted. If the refresh API returns 401, only the pairing that was active when the refresh began is removed, and the user is prompted to pair again.
- VM wake requests are spaced at least 30 seconds apart across all paths for the same pairing. Re-pairing resets the minimum interval and the per-VM wait times. After 401, 403, or 404, wake requests are suppressed for 600 seconds per VM. For 429 and 503, Retry-After is clamped to 30–3600 seconds; if it is absent, the wait starts at 60 seconds and doubles each time. Jitter of up to 25% is added to the wait time. Unlike the upstream Python implementation, a 503 without Retry-After is also subject to exponential backoff.
