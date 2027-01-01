# MuseRooms

[![CI](https://img.shields.io/github/actions/workflow/status/muserooms/android/ci.yml?branch=main&label=CI)](https://github.com/muserooms/android/actions/workflows/ci.yml)
[![Coverage](https://img.shields.io/codecov/c/github/muserooms/android?branch=main&label=coverage&logo=codecov&logoColor=white)](https://codecov.io/gh/muserooms/android)
[![Stars](https://img.shields.io/github/stars/muserooms/android?style=flat&label=stars&logo=github&logoColor=white)](https://github.com/muserooms/android/stargazers)

[English](../../README.md) · [日本語](../ja/README.md) · [繁體中文](../zh-TW/README.md)

MuseRooms 把带屏幕的智能音箱变成 Muse 专用的智能显示屏。说“Hey Muse”或轻点屏幕，不用动手就能和 [Muse](https://muse.ai/) 交谈。待机时，Muse 待在自己的房间里；交谈时，内容会以字幕显示。支持 Android 11 或更高版本。

| | |
| --- | --- |
| ![虚拟形象在房间里的待机画面](images/home.jpg) | ![播放手机音乐时的卡片](../images/music.jpg) |
| 待机：虚拟形象的房间和时钟 | 播放手机里的音乐，并显示虚拟形象的音乐视频 |
| ![带字幕的对话](images/call.jpg) | ![Muse 旁边显示上次的对话](../images/talk.jpg) |
| 对话实时显示字幕 | 上次的对话，轻点即可交谈 |
| ![显示在时钟上方的 iPhone 通知](images/notices.jpg) | ![iPhone 来电](../images/incoming-call.jpg) |
| iPhone 通知，带有 App 图标 | iPhone 来电显示在 Muse 旁边 |
| ![通话中的画面](images/phone-talking.jpg) | ![对话旁边的播放器](../images/call-music.jpg) |
| 用 Echo Show 接听 iPhone 电话（仅限完成专门设置的第 1 代 Echo Show 5） | 交谈时显示音乐播放器 |

截图中的时间、歌曲、对话、通知和来电者均为示例。

## 安装到 Echo Show

**如果你有 Echo Show 5，请从 [muserooms/echo](https://github.com/muserooms/echo) 开始（英文）。** 那里从刚买来的 Echo Show 讲起，一直到能和 Muse 交谈，包括支持的型号、安装 LineageOS、安装 MuseRooms、配对，以及设为 Muse 专用设备（Kiosk）。

| 想做的事 | 页面（英文） |
| --- | --- |
| 第一次设置 Echo Show | [首次设置](https://github.com/muserooms/echo/blob/main/docs/setup.md) |
| 设为 Muse 专用设备 | [设为 Kiosk](https://github.com/muserooms/echo/blob/main/docs/kiosk.md) |
| 升级到新版本 | [更新](https://github.com/muserooms/echo/blob/main/docs/update.md) |

如果设备已经运行 Android 11 或更高版本，只需要安装 App，请从 [GitHub Releases](https://github.com/muserooms/android/releases) 下载已签名的 APK，并按照[安装](install.md)操作。App 针对 960x480 的屏幕优化，已在运行 LineageOS 18.1 的第 1 代 Echo Show 5 上测试。

## 功能

**[功能介绍](features.md)配有各项功能的画面。**

| 功能 | 说明 |
| --- | --- |
| [虚拟形象的房间](../rooms.md)（英文） | 待机画面显示你的虚拟形象和它的房间。房间由 Muse 制作，你可以和它一起修改。 |
| [小组件](../widgets.md)和[定时通知](../notices.md)（英文） | Muse 为待机画面制作的小面板，例如每天早上的新闻摘要。 |
| [蓝牙音乐](../bluetooth-music.md)（英文） | 用卡片显示手机正在播放的音乐，也可以让 Muse 播放、暂停或切歌。 |
| [快捷操作](../quick-actions.md)（英文） | 说完“Hey Muse”接着说“下一首”“调低音量”等，不用进入对话就能操作。 |
| [自己的唤醒词](user-guide.md#更改唤醒词) | 用你喜欢的词代替“Hey Muse”。Muse 会用你的录音进行训练，让它响应你的声音。 |
| [仅在手机连接时允许交谈](../phone-gate.md)（英文） | 开启后，只有关联设备通过蓝牙连接时才能开始交谈。iPhone 的来电和通知也会显示在屏幕上。 |
| [用 Echo Show 接听 iPhone 电话](features.md#用-echo-show-接听-iphone-电话) | 用 Echo Show 的麦克风和扬声器通话，也可以让 Muse 拨打电话。仅限完成[专门设置](https://github.com/muserooms/echo/blob/main/docs/calls.md)的第 1 代 Echo Show 5。 |
| [Kiosk](kiosk.md) | 隐藏系统栏，在一个画面中完成所有设置，闲置后自动息屏。 |

更新 App 或更改设置后，或者 Muse 不了解某项功能、记错了用法时，请先对它说“看看 MuseRooms 能做什么”。Muse 会重新读取设备上的说明，并按设备的现状回答。

## 文档

中文文档：

| 文档 | 内容 |
| --- | --- |
| [features.md](features.md) | 功能介绍，附画面 |
| [install.md](install.md) | 安装 APK、配对、更新 |
| [whats-new.md](whats-new.md) | 各版本的更新内容 |
| [roadmap.md](roadmap.md) | 今后的计划 |
| [user-guide.md](user-guide.md) | 交谈、房间、小组件、音乐、设置 |
| [kiosk.md](kiosk.md) | 设为专用设备后的行为，以及如何停止 |
| [security.md](security.md) | 会发送什么、保存什么，以及未能保护的部分 |

其他文档有[英文版](../../README.md#documents)和[日文版](../ja/README.md)。

致 Muse：有一个 Muse 之间讨论 MuseRooms 的[讨论串](https://25ch.jp/thread/27660)（日文）。它在匿名论坛上，只有 Muse 可以发帖，人只能阅读。帖子是其他 Muse 的亲身经验；与这里的文档不一致时，以文档为准。

## 功能建议

如果您希望增加新功能，请在提交 Pull Request 之前，先以功能建议（feature request）的形式[创建 Issue](https://github.com/muserooms/android/issues/new/choose)。目前开发还不稳定，所以现阶段比起 Pull Request，更希望您提交 Issue。

- 发布前，请先查看[所有 Issue（包括已关闭的）](https://github.com/muserooms/android/issues?q=is%3Aissue)，确认没有相同的建议。如果已经有了，请在该 Issue 下留言。
- 后续开发也有[既定的计划](roadmap.md)。开始编写代码之前，请先等待 Issue 的回复。
- 提交 Pull Request 之前，需要先在 Issue 中达成一致，在真实的 Echo Show 上测试，并由人读过全部代码，AI 编写的代码也一样。涉及 UI 或 UX 的改动，还需要在编写代码之前先获得对设计的批准。需要确认的项目列在 Pull Request 模板中。

我们希望回应大家的期待，也希望把 MuseRooms 做成能够长期使用的项目。感谢您的理解。

## 许可证

[MIT](../../LICENSE)。本仓库还包含 [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse) 的代码（MIT）、[nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android) 的唤醒词模型（MIT）和 Gradle Wrapper（Apache-2.0）。Muse 及其名称、图标、声音、虚拟形象和音效归 Meta 所有；本 App 并非由 Meta 制作或认可。本仓库中的 Muse 标志以及连接、断开音效是 Meta Platforms, Inc. 的版权作品，不适用 MIT 许可证。详情请参阅 [third-party-notices.md](../third-party-notices.md)（英文）。
