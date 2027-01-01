# Notices (widgets at a set time every day)

[日本語](ja/notices.md)

A notice shows a freshly made widget on the Echo Show at a set time. You can use it for a news summary every morning, for example.

## How to use it

Ask Muse like this:

> Every morning at 7, show a summary of today's news on the Echo

Muse registers the schedule with `notice.schedule`. You can check registered schedules with `notice.list` and delete one with `notice.remove`.

## How it runs

1. Muse registers the schedule. It registers the name, the time to show it, a description of what to make, the time to stop showing it, the days of the week, the side (left or right) and the size.
2. Ten minutes before the time to show it, the device asks Muse to make it. The request is a text message sent to a chat only for the device. There is no voice conversation. It does not show in your usual chat history either.
3. Muse makes the content and sends it to the device with `widget.save`. The widget has the same name as the schedule. If a zip template was sent before and the page is built to read `data.json`, Muse sends only the data with `widget.save_data` (see [Widgets](widgets.md)).
4. The device stores the files it receives and shows them on the screen during the set hours. The display happens only on the device. It does not open a muse.ai page.

For example, for a schedule shown from 7:00 to 10:00, the device sends the request at 6:50 and shows what it receives from 7:00 to 10:00.

If the schedule has days of the week, its widget shows by itself on those days only. You can still swipe to it or ask for it on other days.

## When Muse does not answer

While Muse's VM does not answer, the device asks for it to be woken, as it always does, and tries to connect every 15 seconds.

If the device cannot connect to Muse within 4 minutes, it cancels that day's send. The log then shows `Notice <name> not sent`.

## When it could not send

If the time to send the request passed more than an hour ago (because the device was off, for example), the device does not send it that day. It sends as usual the next day. It never sends the same schedule twice in one day.

If you register a schedule after its request time has passed, it starts the next day.

## Limits

| Item | Limit |
| --- | --- |
| Number of schedules | Up to 8 |
| Name | Up to 32 lowercase letters, digits, `-` and `_` |
| Description of what to make | Up to 600 characters |
| Time to stop showing it | If not set, 3 hours after the time to show it |
| Days of the week | If not set, every day. Write them like `mon,tue,wed,thu,fri` |

## Where it is stored

Schedules are stored in `files/notices.json` on the device. The ID of the device's own chat is stored in the same file. The chat is created with the first message, and the same chat is used after that. If a send fails, the device drops the ID and creates the chat again at the next send.

## Checking that it works

To send without waiting for the time, run the command below with adb. A message actually reaches Muse.

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver \
  -a io.github.muserooms.ACTION_SEND_NOTICE --es name <schedule name>
```

## Code

| File | Contents |
| --- | --- |
| `app/.../notice/ScheduledNotice.kt` | One schedule: when it is due, on which days it rests, the message to Muse |
| `app/.../notice/NoticeControls.kt` | The schedules now: which are due, and what became of each one sent |
| `app/.../notice/NoticeStore.kt` | Saving and reading them |
| `app/.../notice/NoticeCommands.kt`, `NoticeGuide.kt` | Commands for Muse, and what Muse reads about them |
| `app/.../notice/ChatFailure.kt` | Whether a message that failed may be sent again, and whether its chat is in doubt |
| `app/.../notice/NoticeSender.kt` | `ensureLoop` (checks every 30 seconds) and `send` (waits for the connection and sends) |
| `app/src/test/.../NoticeScheduleTest.kt` | Tests for deciding the times |
