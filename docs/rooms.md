# The avatar's room

[日本語](ja/rooms.md)

In MuseRooms, each device is a room. On the standby screen, your avatar is in a room that you make with Muse. You can also give the avatar a name. The room is a video: the avatar moves, and the video changes with the conversation (listening, thinking, speaking). This page explains how to have Muse make the room, and what to ask for.

![Example: an avatar in its room](images/room-example-with-muse.png)

## How the room shows

The room is one wide picture, 1440x480 (3:1). The Echo Show 5 screen is 960x480, so it shows the middle part, and the rest continues to the left and right.

| Where | What you see |
| --- | --- |
| Center | The avatar in the middle, with the optional clock and date at the top left. |
| Left (swipe or tap beside the avatar) | The room slides and the avatar moves to the right, beside the widgets. |
| Right | The avatar moves to the left, beside a card with the last conversation. Tap the card to talk. |
| In a conversation | The avatar stands on the left, and the captions show on the right. |

After a minute with no touch, the view goes back to the center.

At night (6 p.m. to 6 a.m.), the night version plays if Muse made one.

## Before there is a room

Until Muse makes a room, an empty white room shows, with your avatar in a circle in the middle and the hint "Ask Muse to "make a room in MuseRooms"." While the avatar downloads, the circle shows the Muse mark softly pulsing.

![The empty room](images/empty-room-base-1440x480.png)

Muse also gets this empty room as a rough guide for where the walls and floor go. Muse can furnish, color and light the room as you like. On a screen that is not 960x480, there is no empty room to start from, and Muse designs the room freely.

## Have Muse make it

Ask Muse "Make a room in MuseRooms". In front of the device, "Make the room" works too. Muse reads how to make it from the device, then works with you in these steps.

1. **Talk it over.** Muse asks what kind of room you want: the mood, colors, season or time of day. Then it sums up the plan and asks "Something like this?". Muse generates nothing until you say yes.
2. **The room alone.** Muse makes a picture of the room with no character in it. Look at it together, and ask for changes until you like it.
3. **The room with the avatar.** From the room picture, Muse makes a second picture with the avatar in the room. The avatar and the room are drawn together in one picture, never pasted on as a cut-out.
4. **The videos.** When you are happy with both pictures, Muse makes the videos, starting from the picture with the avatar in it.

The two pictures are the base of the room. Muse keeps both and gives them to you, so you can share them or use them as the base for another room.

### An example pair

Here is an example of the two base pictures. The avatar is Jolly, Muse's default avatar. Your room shows your own avatar.

| The room alone | The room with the avatar |
| --- | --- |
| ![The room alone](images/room-example-empty.png) | ![The same room with the avatar in it](images/room-example-with-muse.png) |

The room continues past the middle 960 px on both sides, so when the view slides, there is still room to see. The middle part shows the avatar whole, from head to feet.

## The videos

Muse makes the room over several rounds. One round makes up to 6 videos.

1. **First round (daytime, 6 videos):** the usual loop, connecting, listening, thinking, speaking and sleeping (saved as `connect`, `listen`, `think`, `speak` and `sleep`; clips saved under the older names `connecting`, `listening` and so on are renamed on the device).
2. **Later rounds, when you ask:** night versions, short moves such as waving or jumping, a video for while music plays, and one for an incoming call. These are optional.

| Video | When it plays |
| --- | --- |
| The usual loop | All the time on the standby screen |
| Connecting, listening, thinking, speaking | In a conversation, in that state |
| Sleeping | While Muse is suspended, and while the screen rests |
| Music | While music from your phone plays on the Echo Show. Ask for the avatar listening to music or DJing |
| Incoming call | While the iPhone you set rings, beside the caller's card ([phone-gate.md](phone-gate.md#incoming-calls)) |
| Short moves (waving, jumping, any name) | Once, when Muse plays it; then the loop comes back |
| Night versions | From 6 p.m. to 6 a.m., in place of the day ones |

In every video, Muse keeps these three the same as in the usual loop, before anything else. If a video misses one, Muse makes it again.

- The avatar's size
- The room: the same place, with no zoom or shift
- The avatar's design: shape, face, colors and clothes

Every video starts and ends on the same pose as the usual loop, so the screen does not jump when it changes.

## Things to ask

- "Make a room in MuseRooms"
- "Make the room a little warmer, with a plant by the window"
- "Make the night version of the room"
- "Make a video of you waving"
- "Make a video of you listening to music" or "Make a video of you DJing"
- "Make an incoming-call scene for MuseRooms"
- "Give me the two base pictures of the room"
- "Delete the room" (the avatar in the circle shows again)

## Video generation has a limit

Generating videos uses a lot of your Muse quota (tokens). As a rough guide, you can make a round of 6 videos about twice a week. Remakes use the same quota, so settle what you want before you ask.

In the settings, "Room video size" set to "½ (scaled up)" makes Muse generate videos at half the width and height, and the device shows them at twice the size. The picture is a little rougher, but it uses less quota. The default is "Full". The new size applies to videos made after you change it.

## Fix shifts by remaking the video

If the room or the avatar's size shifts between videos, the screen jumps when the video changes. The device does not fix shifts. It uses the generated videos as they are, and it never cuts the avatar out and pastes it onto a background.

If you see a shift, tell Muse which video is off and how, and ask it to remake that video.

- "In the listening video, the room is a little too low. Remake it to match the first frame of the usual loop."
- "In the speaking video, the avatar is too big. Make it the same size as in the usual loop."

## For developers

Muse makes the room with these commands. The full instructions Muse reads are in `scene.brief` (see `RoomControls.kt`).

| Command | What it does |
| --- | --- |
| `scene.brief` | The instructions for making the room on this screen |
| `display.set_scene` | Shows the usual loop, for day or night |
| `display.clear_scene` | Removes the room |
| `scene.add_action` | Saves a state loop or a short move under a name (`-night` for the night version) |
| `scene.action` | Plays a saved short move once |
| `scene.list`, `scene.remove_action` | Lists or deletes saved clips |

The example pictures (`room-example-empty.png`, `room-example-with-muse.png`) were made by Muse and show Jolly, Meta's character; see [third-party-notices.md](third-party-notices.md).
