# Differences from the official specification (missing and different)

[日本語](ja/muse-sdk-gaps.md)

This document lists what MuseRooms lacks and where its design differs from the official one. MuseRooms means this app and the forked SDK [muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android). The reference is the [summary of the official specification](https://github.com/muserooms/muse-gadget-android/blob/main/docs/ja/protocol-spec.md) (Meta's official SDK, commit `761f983`). The code checked is `main` as of 2026-12-27.

Items have one of three severity levels. No item was found at the high level.

| Severity | Criteria |
| --- | --- |
| High | The exchange with Muse does not work, or a security or privacy rule is broken |
| Medium | Visible behavior differs from the official one |
| Low | A small difference, or an optional feature |

An item marked "unverified" means we have not checked how Muse's server or app actually handles it.

How far the SDK itself matches the official one is in the SDK's [conformance.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/ja/conformance.md). This document covers the differences between this app's design and the official one.

## Summary

| # | Item | Type | Severity | Status |
| --- | --- | --- | --- | --- |
| 1 | Does not wake the VM when the VM cannot be reached | Different | Medium | Kept (policy) |
| 2 | The previous owner's data stays after unpairing or re-pairing | Missing | Medium | Fixed |
| 3 | Never records a crash report | Missing | Medium | Not sent by default (policy) |
| 4 | Does not compensate for audio latency | Missing | Medium | Fixed (not yet verified in a call on the device) |
| 5 | The silence timeout is much shorter than the official one (45 seconds) | Different | Medium | Kept (policy) |
| 6 | The wake word is on from the start, and the microphone is always open | Different | Medium | Kept |
| 7 | Does not send the audio just before the wake word (pre-roll) | Different | Medium | Kept (policy) |
| 8 | Does not use the mechanism that ends a falsely detected wake word (5-second `no_speech`) | Missing | Medium | Kept |
| 9 | Retries at once after a token refresh fails | Different | Medium | Fixed |
| 10 | Refreshes the token on a separate timer, not before the query | Different | Medium | Fixed |
| 11 | Reads `vm_state: SUSPENDED`, which is not in the official spec, and does not connect | Different | Medium | Kept |
| 12 | Command failures have a different shape from the Linux client, and use error codes that are not in the spec | Different | Medium | Fixed |
| 13 | Some command descriptions are longer than 300 bytes | Different | Low | Fixed |
| 14 | No wait of at least 15 seconds after a rejection | Missing | Low | Fixed |
| 15 | Healthy session check and the wait before reconnecting | Different | Low | Fixed |
| 16 | Does not report when the SDK token changes | Missing | Low | Fixed |
| 17 | No `device.skills` | Missing | Low | Fixed |
| 18 | Other small differences (listed below) | — | Low | Partly fixed |

### Fixed on 2026-12-27

Items 9, 10, 14 and 15 were fixed by dropping the app's own connection retry loop and moving it to the SDK's `GadgetService`. The token is refreshed before the query, and after a failure the app waits 5 minutes. When rejections continue, the wait is at least 15 seconds. A connection counts as healthy 30 seconds after registration, and the app reconnects after 1 second. The timer that refreshed the token every 60 seconds was removed. The app keeps its own behavior through `ServicePolicy`, `retryNow()` and `reconnect()`, which were added to the SDK. That own behavior is: letting the VM rest, reading `SUSPENDED`, waiting while offline, and connecting at once when Wi-Fi comes back.

For item 16, when an SDK token other than the one used for pairing is registered, the app now unpairs at once and goes to the pairing screen. The SDK's own notification (`SdkTokenChanged`) is only logged.

For item 2, the SDK's `GadgetStateStore` got a way to register the owner's data. The app registers the room scenes that Muse made (`room`), the widgets (`widgets`), the notices (`notices.json`) and the history of the iPhone's notifications and calls (`phone_notices.sealed`). The pinned notes, quick actions and browser cookies are cleared by the app when the SDK tells it that the owner is gone (`onOwnerGone`). These are deleted on unpairing, a rejection from Muse, an expired token, and a new pairing. They are also deleted when the user pairs again with the same account (as in the official design). Screen, call and kiosk settings are device settings, so they stay.

For item 3, the app does not send reports by default. For that reason, the app does not pass `crashReports` when it connects. On the SDK side, `fault.cause` now fits in 47 characters. The SDK also added recording parts (`watchRun`, `installUncaughtHandler`) for apps that decide to use reports.

For item 4, the SDK's playback and recording parts now measure the latency from Android's audio timestamps and report it. The app uses these parts, so the fix applies as it is.

For item 12, the app returns `unknown_skill` for an unknown command, and changes `cancelled`, which is not in the spec, to `failed`. The app's own codes (`not_found` and others) stay.

For item 13, the descriptions of `scene.action`, `widget.save` and `notice.schedule` were shortened to 300 bytes or less. The details that were cut are in the per-topic guide (`muserooms.guide`).

For item 17, the app now returns the list of registered commands for `device.skills`.

In SDK v0.4.0, the advertising data follows the official layout. The service UUID is in the main advertising data, and the name is in the scan response. `wifi_failed` now has a reason, and the SDK warns when it detects a retired root certificate. Class and method names also match the official ones (`VoiceCall` and others). These three were removed from "Other small differences".

Of item 18, these three were fixed:

- Run commands that arrive before the registration response
- Ignore text frames once encryption is ready
- Close the connection when a received message is larger than 128 KiB

---

Each item below describes the state before the fix.

## Severity: Medium

### 1. Does not wake the VM when the VM cannot be reached

In the official design, when the VM cannot be reached (502/503/504), the client wakes it with `POST /vm/wake`. It wakes the VM at most once every 30 seconds, and waits 10 minutes after 401/403/404 (linux/AGENTS.md:280-302, linux/service.py:483-484).

MuseRooms follows a policy of "letting the VM rest", so it does not wake the VM. It only checks at intervals of 15 seconds to 2 minutes. It wakes the VM only when a conversation starts and when it sends a notice (`ServicePolicy(wakeUnreachableVm = false)` passed to `GadgetService`).

The effect: when Muse's VM sleeps, the Echo cannot connect until someone uses it from another device or starts a conversation. On the morning of 2026-12-27, it took 2 minutes to connect after a restart for this reason.

By default, the SDK's `GadgetService` wakes the VM as the official design does. Not waking the VM is the app's policy.

### 2. The previous owner's data stays after unpairing or re-pairing

The official Linux client deletes the contents of the state folder when it unpairs and before a new pairing. It keeps only fixed items such as the identity (linux/config.py:44-53, 453-458).

MuseRooms deletes only the pairing, the unpair marker, the refresh record and the crash record. These stay:

- The room scenes and motions that Muse made (`filesDir/room`)
- Widgets (`filesDir/widgets`)
- Pinned notices and call settings (SharedPreferences)

The effect: when the device is given to someone else, the next owner can see the previous owner's scenes and widgets. This is not a required rule of the protocol. Still, it goes against the official idea of not keeping anything from the previous owner.

### 3. Never records a crash report

In the official design, after a crash the client tells Muse with `link.error_report` (ERROR_REPORT.md).

In MuseRooms, the SDK has a report mechanism (`CrashReports`), and the app passes it when it connects. However, nothing in the app calls the code that records a crash (`recordCrash` and others). So there is nothing to send.

Also, the SDK's `fault.cause` holds the class name up to 64 characters, but the official limit is 47 characters. When the limit is exceeded, the whole report is dropped.

### 4. Does not compensate for audio latency

In the official half duplex, after playback ends the client mutes the microphone for "output latency + 0.2 seconds + input latency". The latency values come from the audio device (linux/voice_call.py:271-282, 980-985).

In MuseRooms, the SDK (v0.3.0 candidate) can now take the latency. But the app does not pass a value, so the latency stays 0 (it creates `AndroidPcm24kTrack()` with no arguments).

The effect: the microphone may open while the end of the reply is still coming out of the Echo Show's speaker. In that case, the app sends Muse's voice as the user's voice.

### 5. The silence timeout is much shorter than the official one

In the official design, the call ends after 45 seconds of silence. While conversation turns are in progress, this timer stops. The limit for the whole call is 300 seconds (linux/voice_call.py:294).

MuseRooms splits the silence time into three situations: until the first words, after the user spoke, and after Muse asked a question. It ends the call after 7/15/30 seconds (standard), 7/10/20 seconds (short) or 14/30/60 seconds (long). For the last 5 seconds it shows a countdown.

The effect: calls end much sooner than in the official design. This is intended.

The limit for the whole call is 30 minutes, not the official 300 seconds. A silent conversation ends after the silence time, so the limit exists only to stop a conversation that never goes silent. Also, when the limit is reached while Muse is still speaking or thinking, the app waits until Muse finishes, then ends the call. It waits up to 2 minutes. The official design cuts the call at the limit, even in the middle of speech.

### 6. The wake word is on from the start, and the microphone is always open

In the official design, the wake word is off by default. The model is described as "experimental, and turned on by the user's choice" (linux/README.md:319).

In MuseRooms, it is always on, with no switch in the settings. To stop it from listening, turn the microphone off by holding the top button.

Audio is not sent outside unless a conversation is in progress, so no audio leaks. Still, this departs from the official rule that "the user chooses to turn it on".

### 7. Does not send the audio just before the wake word (pre-roll)

In the official design, the client also sends Muse the 1 second of audio before and including the wake word (linux/wakeword_input.py:32-33).

MuseRooms does not send this audio (`includePreRoll = false`). Outside a conversation, it does not even keep the recent audio in a buffer.

The effect: when the user says "Hey Muse, what's the weather tomorrow?" in one go, the first words may be lost. For privacy, MuseRooms's design is the more careful one.

### 8. Does not use the mechanism that ends a falsely detected wake word

In the official design, a voice call started by the wake word ends with `no_speech` when there is no voice for 5 seconds after the pre-roll (linux/cli.py:294-299).

MuseRooms does not use this mechanism (`wakePreRollBytes = null`). Instead, its silence timer of "7 seconds until the first words" ends the call. Its voice detection threshold is also 120, not the official 300 (RMS).

The effect: when the wake word is falsely detected in a quiet room, the connection stays open for 7 seconds.

### 9. Retries at once after a token refresh fails

In the official design, after a refresh fails, the client waits 300 seconds. This is the same for an urgent refresh (linux/service.py:83, 441-450).

In MuseRooms, when the refresh after a 401 from `fetch_vms` fails, it retries after 15 seconds. When the request may have reached the server, it retries after 60 seconds. The regular refresh after 3 hours is also tried every 60 seconds.

The effect: during an outage, the app sends requests to the token refresh endpoint 5 to 20 times more often than the official client.

### 10. Refreshes the token on a separate timer, not before the query

In the official design, the client refreshes the token before `fetch_vms` if it has expired (linux/service.py:426-433).

In MuseRooms, a separate task that runs every 60 seconds does the refresh. The connection retry loop refreshes only after a 401 comes back.

The effect: the first query after being offline for 4 hours or more always gets a 401. The two refreshes can also overlap. In that case, the SDK's mutual exclusion treats one of them as "already refreshed".

### 11. Reads `vm_state: SUSPENDED`, which is not in the official spec, and does not connect

In the official design, the client does not read the state field from `fetch_vms`. When the VM cannot be reached, the client wakes it (item 1).

In MuseRooms, the app does not connect to a VM whose `vm_state` is `SUSPENDED`, and shows the suspended screen. This design comes from the upstream repository (nuitsjp/echo-muse).

The server does send this field. On 2026-12-27 we called `fetch_vms` and confirmed that it returns `vm_state: RUNNING`. We have not seen `SUSPENDED` yet. When `SUSPENDED` comes, the behavior differs from the official one. The official client would try to connect, and wake the VM if it cannot reach it.

### 12. Command failures have a different shape

The official Linux client returns `{"ok":false,"error":"<string>"}`. The Skills spec uses the shape `error:{code, message}`, where code is one of `unknown_skill`, `invalid_params`, `busy`, `unsupported`, `failed` and `timeout`.

Since SDK v0.8.0, MuseRooms returns the Linux client's shape, `{"ok":false,"error":"<message>"}`. Each message says on its own what went wrong and what to do next. MuseRooms still uses more than 30 codes of its own (`unpaired`, `permission_required`, `not_found`, `too_large` and others), but they stay on the device, in its logs and call diagnostics; Muse does not receive them. An unknown command answers `"unknown command"`.

## Severity: Low

### 13. Some command descriptions are longer than 300 bytes

The official limit is 300 bytes (protocols/README.md:458-459). These three are over the limit:

| Command | Length | File |
| --- | --- | --- |
| `scene.action` | 407 bytes | RoomCommands.kt |
| `widget.save` | 455 bytes | WidgetCommands.kt |
| `notice.schedule` | 338 bytes | NoticeControls.kt |

The Linux client does not check this limit. Whether Muse truncates them is unverified.

### 14. No wait of at least 15 seconds after a rejection

In the official design, the client waits at least 15 seconds after 401/403 or a rejected registration (linux/service.py:61, 481-482). MuseRooms, as with a normal disconnect, starts the wait at 2 seconds and doubles it each time.

### 15. Healthy session check and the wait before reconnecting

In the official design, a session that has been registered for 30 seconds or more counts as healthy. In that case the client reconnects after 1 second, and the wait goes back to 2 seconds.

MuseRooms counts a connection as healthy after 30 seconds or more from connecting, and reconnects after 1.5 seconds. On the next failure, it starts the wait at 1.5 seconds and doubles it each time. The check when there is no pairing also runs every 3 seconds, not every 30 seconds as in the official client.

### 16. Does not report when the SDK token changes

The official Linux client warns when it pairs and when the SDK token changes. The SDK can emit that notification (`SdkTokenChanged`), but the app does not receive it. So when the token is replaced or revoked, the app keeps failing without showing an error until the user pairs again.

### 17. No `device.skills`

The Skills spec says a Wi-Fi gadget answers `device.skills`. The Linux client does not implement it either, so the effect is small.

### 18. Other small differences

- Ignores `timeout_ms` in a command call and uses a timeout per command
- Drops commands that arrive before the registration response (the Linux client runs them)
- Closes the connection when a text WebSocket frame arrives (the Linux client ignores it)
- No 128 KiB limit on received messages
- Replaces results larger than 96 KiB with `failed`
- `platform` is `"android"`
- The app's retry loop does not clean up again a pairing whose unpairing failed partway (the SDK's `GadgetService` does clean it up again)
- The SDK's Wi-Fi setup modes (`TOKENS_ONLY`, `CONFIGURE_WIFI`) differ from the official ones in some points, but the app does not use them

## Features only in MuseRooms

These are features that MuseRooms added and the official design does not have. They do not break any official rule.

| Feature | Description |
| --- | --- |
| About 50 own commands | `display.*`, `scene.*`, `widget.*`, `notice.*`, `phone.*`, `media.*`, `chat.*`, `browser.*`, `quick.*`, `sound.speak`, `audio.set_volume`, `muserooms.guide`, `muserooms.health` and others. They use no reserved names. The registration message fits within the 256 KB limit. |
| Device guide | `device.guide` is about 4 KB and fits within the 4096-byte limit. It uses two levels: detailed guides are returned per topic by `muserooms.guide`. |
| Ending a conversation with end words | The app reads the transcript of the user's speech and ends the call on a goodbye phrase. The official design leaves ending to Muse (`session_control` stop). A misheard word can end the call. |
| Quick actions | When the first words after the wake word are only "next song", "show the weather forecast" or a registered phrase, the app performs the action and ends the call. The official design does not have this. |
| Captions of the user's own words | The ESP32 firmware reads the transcript, but the Linux client does not. Not shown in video calls. |
| The "Hey Muse" model | While the device is in Japanese, the app uses a model that learned Japanese and English pronunciation (`HeyMuse`), because the official one learned only English. In other languages, and when that model does not run, it uses the official one. |
| Quiet voice detection | When the RMS level stays at 120 or more for 80 ms, it counts as sound. In a conversation with video, about 0.3 seconds of it count as speech and start the silence timer anew; a shorter sound only leaves at least 3 seconds before the end. In a voice conversation, only what the server takes for speech counts. It never mutes audio. |
| Handling of unconfirmed conversation ends | Follows the ESP32 firmware rules (up to 3 times in 10 minutes, no retry on 4xx). Unlike the Linux client, the app goes back to listening for the wake word by itself once it gives up. |
| Preparing before a conversation | The app connects the voice call session ahead of time, so conversations start sooner. The official client connects for each call. |
| A 1-second wait after a conversation, and dropping audio between sound effects | The official design does not have these. |
| Interrupting a video call | The app stops local playback and opens the microphone, but sends nothing to Muse. |
| Permission checks | Some commands wait until the user allows them on the device's screen. |
| Admin entry point from ADB | `AdminCommandReceiver`. Protected by the DUMP permission. |
| Token encryption | The app stores the SDK token and the pairing information (the device's access token and refresh token) encrypted with an Android Keystore key (`AndroidKeystoreSealer` in SDK v0.5.0). The official client uses plain-text files. |

## Confirmed to match the official design

- Bluetooth chunking, the pairing v5 steps, transcript, keys, cipher setup, timeouts and command handling
- `device_info` fields, node id, the server allow list, how `preferred_vm_id` is checked, the check before saving, and `sdk_token` in `pairing_confirmed`
- How the token refresh is sent and the "may have reached the server" decision, the refresh record, and revoking and holding on 401
- VM selection (3 and 4), redirects only to the same host, the check for compromised root certificates, and the setting that keeps tokens out of backups
- The Noise name, the empty prologue, the third message, nonces, the chunk limit, GADGET=6, length-prefixed control messages, keepalive, the 256 KB limit, `device_family:"gadget"`, how `model_id`/`model_name` are checked, the 4096-byte guide, 4 concurrent calls, answering `device.guide` at once, the unpair notification, handling of 401/403/502 to 504, the 20-second ping, and `/chat/stream`
- The first two lines of a voice call, `end_call_stop`, how readiness is checked, error handling, reply handling (ReplyGate), playback, barge-in and `response.cancel`, the 24 kHz format and send rate, not sending `screen`, and the end-call body and the check of its response
- The video call media-endpoint and JOIN, ICE, priorities, the 4-second/30-second consent freshness check, PT and SSRC, the rate of keyframe requests, the 0.3 seconds the microphone stays muted after playback, and the 10-second `media_lost`

## Candidates for future work

1. Check item 4. In a call, confirm that the microphone no longer picks up the end of the reply.
2. Items 1 and 11 (how to wake the VM). Whether to wake a sleeping VM is a policy question. With `ServicePolicy(wakeUnreachableVm = true, skipSuspendedVm = false)`, the app follows the official design and the Echo can always connect. In exchange, the VM can no longer rest.
3. Items 5 to 8 (conversation and wake word). The current design intends to end calls early and not to send the audio before the wake word. Decide by preference whether to change it.
