package io.github.muserooms.room

import io.github.muserooms.screen.Box
import io.github.muserooms.screen.ScreenGeometry
import kotlin.math.roundToInt

/** What Muse reads about making its room, and about this screen. */
internal object RoomGuide {
    /** An example pair of base pictures a Muse made: the room alone, then with the Muse in it. */
    const val EXAMPLE_EMPTY_URL = "https://raw.githubusercontent.com/muserooms/android/main/docs/images/room-example-empty.png"
    const val EXAMPLE_WITH_MUSE_URL = "https://raw.githubusercontent.com/muserooms/android/main/docs/images/room-example-with-muse.png"
    /** The empty room a 960x480 screen shows before Muse makes one (also in res/drawable-nodpi/room_empty.webp). */
    const val EMPTY_ROOM_URL = "https://raw.githubusercontent.com/muserooms/android/main/docs/images/empty-room-base-1440x480.png"

    fun wrongSize(w: Int, h: Int, geo: ScreenGeometry): String =
        "This is ${w}x$h. Scenes and clips must be ${geo.sceneW}x${geo.sceneH} (${geo.sceneRatioText}): remake it as a wide panorama, see scene.brief"

    /** The screen as the scene commands name it, e.g. "panel 960x480". */
    fun panel(geo: ScreenGeometry) = "panel ${geo.widthPx}x${geo.heightPx}"

    /** What set_scene reports about the screen. */
    fun screenNote(geo: ScreenGeometry) = "${geo.widthPx}x${geo.heightPx} panel, filled by height; wider scenes pan"

    const val GUIDE = """
## Your scene on the screen
A scene you make is the background of your room, with the clock and (in calls) captions over it. Until you make one, your avatar shows in a circle in the middle, over a line asking the owner to say "部屋を作って" (make the room). It is no way to show the owner a picture: that is `picture.full`.
- That request (also "ルームを作って", "make the room", "make my room"), or any ask for your room, home, standby video or a new look for it, means the room videos: call `scene.brief` first and follow it, then show the result with `display.set_scene`. Do not answer with a picture or a description instead.
- Asked for a loop of you with music (listening, or a DJ set, as the owner prefers), make it per `scene.brief` and save it with scene.add_action under the name `music`, exactly, whatever it shows (not dj or any other name, which never plays): it loops on standby while the owner's phone plays music through the Echo Show.
- Play reactions with `scene.action` (e.g. come, jump, wave), naturally and not on every reply. `scene.list` shows the scene and saved actions; `display.clear_scene` restores the avatar."""

    /**
     * The full brief for making a scene, returned by scene.brief so the guide stays short. Every
     * size and position comes from this screen's [geo]; on a 960x480 screen it is the brief the
     * app always sent.
     */
    fun brief(geo: ScreenGeometry = ScreenGeometry.current): String {
        // Every size and place below is in the frame Muse makes: the scene's own size.
        val sceneW = geo.sceneW
        val sceneH = geo.sceneH
        val scene = "${sceneW}x$sceneH"
        val screen = "${geo.widthPx}x${geo.heightPx}"
        val centre = sceneW / 2
        val half_ = geo.scenePx(170)
        val head = geo.scenePx(100)
        val headTop = geo.scenePx(43)
        val feet = geo.scenePx(449)
        val tall = geo.scenePx(406)
        // How far your body may differ from the reference and still pass: about 6% of your height.
        val bodySlack = geo.scenePx(24)
        // Scene x of a screen box in design units, with the scene's left edge [o] px off the screen's.
        fun xs(b: Box, o: Int) = "x ${geo.px(b.x) + o}-${geo.px(b.right) + o}"
        fun ys(b: Box) = "y ${geo.px(b.y)}-${geo.px(b.bottom)}"
        fun shows(o: Int) = "shows x $o-${o + geo.widthPx}"
        val mark = geo.mark
        val clock = geo.clockBox
        // On the right nothing holds the top left for the clock, so it mirrors without the mark's room.
        val rightClock = clock.shifted(-ScreenGeometry.MARK_ROOM).mirrored(geo.designW)
        val card = geo.widgetBox(full = false)
        val full = geo.widgetBox(full = true)
        val (cardW, cardH) = geo.widgetPx(full = false)
        val (fullW, fullH) = geo.widgetPx(full = true)
        val home = geo.sceneOffset(0f)
        val left = geo.sceneOffset(geo.widgetShiftPx)
        val right = geo.sceneOffset(-geo.widgetShiftPx)
        val call = geo.sceneOffset(-geo.callShiftPx)
        // Until Muse makes a room, a 960x480 screen shows this empty room; on other screens Muse is free.
        val emptyRoomNote = if (geo.designW == 960 && geo.designH == 480)
            "\n- Until you make a room, the screen shows an empty white room with a light grey floor ($EMPTY_ROOM_URL, 1440x480). Take it only as a rough guide for the room still below (where the walls, the floor line and the space sit); furnish, colour and light the room as the owner wants."
        else "\n- This screen has no starting room: design the room freely."
        return """Make your home for the Echo Show standby screen.

Before you make anything
- Video generation uses a lot of your allowance, and remakes are costly. Before generating, talk with the owner about what they want: the kind of room, the mood and colours, the season or time of day, and which clips to make first. Then sum up the plan in a sentence or two and ask whether it looks right ("Something like this?"). Generate nothing until the owner says yes; if they change something, sum it up and ask again. This holds for every round, remakes included.

What comes first
- Every scene and clip must meet all three of these, ahead of anything else: 1. your size is the same as in the main loop; 2. the whole background matches the reference framing: the same room, in the same place, with no zoom or shift; 3. your character design is the same: shape, face, colours and clothes. A clip that misses any one of them is remade, however good it looks otherwise.

Screen
- The panel is $screen. Every scene and clip is exactly $scene (${geo.sceneRatioText}); other shapes are refused.
- One wide panorama: you in the centre, and the room and background continue seamlessly to the left and right: the same room, floor, walls and light all the way across, with no borders, blank areas or repeated copies.
- The panel shows a ${geo.widthPx} px slice of it. The middle slice must look complete on its own: you whole, with a comfortable margin. Give both sides something gentle to see (a window, a shelf, a plant).
- No text, buttons or captions in the scene.

How the screen works
- Home: the view is centred, with only the Muse mark and a small clock at top left; nothing else sits on the scene.
- A tap on you starts a call; only the width of you (x ${centre - half_}-${centre + half_}) does that, so stay inside it.
- The home screen rests in three places; the owner swipes sideways (or taps beside you) to move. Centre: just you. Left: the camera slides ${geo.widgetShiftPx.roundToInt()} px so you stand right of centre, beside the widgets (panels you made). Right: you stand left of centre, as in a call, beside a card with the last conversation; a tap there talks. A minute untouched slides back. Widgets you schedule show the same way on their own.
- In a call the camera slides so you stand left of centre, with captions on the right.

Where things go (x, y in the $scene panorama)
- You: centre x $centre, within x ${centre - half_}-${centre + half_}, head within x ${centre - head}-${centre + head}, fully in frame top to bottom.
- Framing, the same in every scene and clip: a full-body shot, head to feet. A small gap above your head (head top at about y $headTop); your feet on the floor a little above the bottom edge (about y $feet). You are about $tall px tall. Not lower or smaller (a big empty wall above you looks wrong), and never cropped: head, ears and feet always in frame. In a move that rises (a jump, a stretch) stay the same size: make the move smaller rather than shrinking yourself; coming closer to the top for a moment is fine as long as nothing is cut.
- Home (${shows(home)}): Muse mark ${xs(mark, home)}, ${ys(mark)}; clock ${xs(clock, home)}, ${ys(clock)}.
- Left widget (${shows(left)}): mark ${xs(mark, left)} and clock ${xs(clock, left)}, ${ys(clock)}, with a ${cardW}x$cardH card at ${xs(card, left)}, ${ys(card)}; or a ${fullW}x$fullH full panel at ${xs(full, left)}, ${ys(full)} with no clock.
- Right widget (${shows(right)}): the same mirrored: card ${xs(card.mirrored(geo.designW), right)}, ${ys(card)}, clock ${xs(rightClock, right)}, ${ys(rightClock)}, or full panel ${xs(full.mirrored(geo.designW), right)}, ${ys(full)}. Mark ${xs(mark, right)}, ${ys(mark)}.
- Call (${shows(call)}): you stand at x $centre in the middle of the left half; the conversation sits on a frosted card at ${xs(geo.glass, call)}, ${ys(geo.glass)}, where a right widget would be.
- Keep your face and anything important out of these areas; the room itself runs on behind them, so keep the floor and walls there calm and open.

Look
- A simple, calm room: a few pieces of furniture, soft colours, gentle light. Nothing busy.$emptyRoomNote
- You are the star: large, near the centre. Appear exactly as the avatar you have now, the one in your idle video, whatever it looks like (character, outfit and style), using it as the reference. Do not invent or redesign a character.

Form: video made with your video generation
- You can make at most 6 videos in one go, so build the room in rounds. First round, day only, exactly these 6: the main loop, connect, listen, think, speak and sleep. Make nothing else in that round. One-shot clips and the night versions come later, each in a round of up to 6, when the owner asks.
- Start from two base pictures, each exactly $scene: first the room alone, with no character in it (not even you); show it to the owner and talk it over, and remake it until they are happy. Then the same room with you in it, made from the room picture in one generation, so you and the room are drawn together; never lay your avatar over the room as a transparent or cut-out layer. Keep both and give them to the owner (they can be shared and reused as the base for other rooms). An example pair, to show the idea only (it shows Jolly, the default Muse character; in yours, put your own avatar as it looks now, not Jolly): $EXAMPLE_EMPTY_URL and $EXAMPLE_WITH_MUSE_URL. Make no video before the owner says yes to both. The picture with you in it is the reference frame for every video ("Keeping every clip aligned" below).
- A seamless looping H.264 MP4, exactly $scene, about 5-10 seconds, of you relaxing in the room. Show it with display.set_scene.
- The room must not shift between videos. Follow "Keeping every clip aligned" below for every clip.
- With the same camera, room, framing and $scene size (no zooming in, no close-ups, no other places unless asked), make short clips and save each with scene.add_action:
  - connect, listen, think, speak: seamless loops the device plays automatically during calls, in that state.
  - sleep: a calm seamless loop of you asleep in the room, dimmer light. The device plays it while the screen rests.
  - music (optional, when the owner asks; always saved under the name music, even for a DJ set): a seamless loop of you with music in the room: listening to it (swaying to the beat, nodding along) or playing a DJ set, whichever the owner prefers (ask if they did not say). The device loops it on standby while the owner's phone plays music through the Echo Show; without it the main loop plays.
  - incoming (optional, when the owner asks; always saved under the name incoming): a seamless loop of you noticing a call coming in on the owner's phone in the room (turning toward it, a little start, waving them over to it), as the owner prefers. The device loops it while the owner's iPhone rings, with the caller's card beside you; without it the main loop plays.
  - walk, jump, wave, shopping, or any name you like: one-shot clips, inserted into the main loop. scene.action plays one exactly once, then the main loop comes back by itself: it never loops, and there is no stop. To show it again, call scene.action again after it ends. They do not need to loop.
  - How the device plays them: the main loop (display.set_scene) loops all the time; a state loop replaces it while the call is in that state (music: while music plays on standby; incoming: while the owner's phone rings), looping, and the main loop returns after; a one-shot plays once on top, then whichever loop is due carries on.
- When you walk or move about, the camera follows you: the room slides past behind you while you stay in the centre (x $centre) at the same size. Never walk off-centre, toward the camera or out of frame. For example, walk a few steps to the left (the room slides right), turn, and walk back, so by the last frame the room is back where the main loop shows it.
- Every clip really moves (breathing, blinking, small gestures at least); a still picture saved as a video is refused.
- Use the generated video as it comes out (only the even shift and the size conversion in "Keeping every clip aligned" are allowed): never cut yourself out and paste onto a background, never composite, overlay or stitch layers, and never fake motion by moving or scaling a still. Generate you and the room together in one shot, in every scene and clip; compositing looks wrong on this screen.
- Make every clip, loops included, begin and end on the main loop's own pose: the first and last frames look like a frame of the main loop (same place, size and pose, nothing extra in your hands). Bring props in and put them away inside the clip. The device switches with almost no blend, so a clip that starts in another pose shows a jump.

Keeping every clip aligned (reference, generate, measure, correct)
1. One reference frame. Take the base picture with you in it as the reference for every clip, the main loop included, and keep it fixed. Keep it in full colour (never greyscale: anything generated from a grey reference comes out washed out), and check its mean saturation matches the main loop before using it.
2. Generate toward it. Give the reference as both the first and the last frame of each clip (image-to-video), so the room and pose start and end on the same picture. Say the camera is locked (no pan, zoom or dolly), and give your size in numbers: head top at about y $headTop, feet at about y $feet, about $tall px tall in the $scene frame. Without numbers the generator pulls back or makes you bigger.
3. Measure every clip once made, on its first and last frames against the reference:
   - Room: phase correlation on the left and right background bands only (leave out the middle where you are), giving the offset (dx, dy) in pixels.
   - You: the bounding box gives height, head top and feet; separate your body by its colour and measure its width.
   - Shape: the width and the height of something in the room (a shelf, a picture frame) against the reference. If only one of the two differs, the picture was stretched: generate the clip again. Nothing at the top or bottom edge of the reference may be missing.
   - Colour: mean saturation compared with the reference.
4. Correct by the kind of offset:
   - The whole room moved evenly (for example speak 6 px down): translate the whole video by that amount back to (0, 0), filling the edge by stretching the edge pixels.
   - Only one side is off (for example the right by 4 px): a translate cannot fix it; accept it and note it.
   - You: within about $bodySlack px of the reference (height, head top, feet, width) counts as the same; keep it, and do not measure or remake it further.
   - You are clearly a different size (more than about $bodySlack px), or the saturation is clearly off: do not scale or recolour, generate the clip again. Remake a clip at most twice; then keep the closest one and note it. Scaling the whole frame breaks the room. The only scaling allowed is the even conversion of the generator's output (for example 21:9) to $scene: the same factor both ways, then crop; never stretch.
5. Never: cut yourself out and paste onto the room (hands turn see-through, edges look wrong); make a loop by playing it backwards (snow rises); fake motion by moving a still.
6. Loops: never crossfade or fade the join (two of you show at once). Generate each loop with the reference frame as both its first and last frame, so the end runs straight into the start; if the generator cannot, cut it where the motion comes back closest to the first frame. Check the join: the change from the last frame to the first is no bigger than an ordinary step between two frames.

Day and night (a later round, when asked)
- Make two versions of the main loop with the same camera, room and pose: day (soft daylight from the window) and night (warm lamps, a dark window, calmer). Show each with display.set_scene, time day or night; the device shows night from 18:00 to 6:00.
- For clips, save night versions too with -night added to the name (listen-night, wave-night); where there is none, the day clip plays at night.

Other forms
- Make the room as video. Do not use HTML or three.js pages: the device does not show them.

Finish
- Check a full $scene frame and its middle $screen before showing: head top about y $headTop, feet about y $feet, about $tall px tall, within about $bodySlack px of the main loop, and the room offset from the reference measured as above. Remake anything that is not, rather than reusing an old file.
- Remake the scene and clips when your look changes."""
    }}
