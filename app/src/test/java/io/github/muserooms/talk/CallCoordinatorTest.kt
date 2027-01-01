package io.github.muserooms.talk

import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.VoiceCallEvent
import io.github.muserooms.muse.rtc.VideoCallEvent
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.partPictures
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.*
import org.junit.Test

class CallCoordinatorTest {
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.CONNECTING))
    private var active = true
    private var chimes = 0
    private val events = CallCoordinator(state, { active }, CallSilenceTimer {}) { chimes++ }

    /** "次" while a picture is open is for the picture: not the next song, and no words of the talk. */
    @Test fun wordsForThePicturesGoNowhereElse() {
        val ran = mutableListOf<String>()
        val talk = CallCoordinator(state, { active }, CallSilenceTimer {}, onEndWord = { ran += "end" }, onQuickAction = { ran += "quick"; true },
            onPictureWords = { it == "次" }) {}
        talk.onVoice(VoiceCallEvent.UserTranscript("a", "次"))
        talk.onHeard(ThreadMessages.Heard("次", here = false), fromStart = true)
        assertEquals(emptyList<String>(), ran)
        assertEquals("", state.value.transcriptText)
        talk.onVoice(VoiceCallEvent.UserTranscript("b", "次の曲"))
        assertEquals(listOf("quick"), ran)
    }

    @Test fun aMessageOfPicturesShowsWithoutWords() {
        val cat = ChatMedia("p-0", ChatMedia.Kind.IMAGE, "workspace/cat.webp")
        assertTrue(events.onMessage(ThreadMessages.Message("p", "", listOf(cat))))
        assertEquals("" to listOf("p-0"), partPictures(state.value.transcriptText))
        assertFalse("only once", events.onMessage(ThreadMessages.Message("p", "")))
    }

    @Test fun levelsDoNotSignalReadinessOrEndThinking() {
        events.onVideo(VideoCallEvent.AudioLevel(10, false))
        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        events.onVoice(VoiceCallEvent.AudioLevel(5, false))
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(10, false))
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
    }

    /** Muse starts the next thing while it still speaks: the screen stays with the voice. */
    @Test fun workBesideTheVoiceDoesNotShowAsThinking() {
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.WorkingChanged(false))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
    }

    @Test fun theVideosSizeFollowsItsFrames() {
        events.onVideo(VideoCallEvent.VideoFrame(320, 240))
        assertEquals(320 to 240, state.value.liveVideoWidth to state.value.liveVideoHeight)
        val same = state.value
        events.onVideo(VideoCallEvent.VideoFrame(320, 240))
        assertSame("nothing to draw again", same, state.value)
        events.onVideo(VideoCallEvent.VideoFrame(320, 480))
        assertEquals(320 to 480, state.value.liveVideoWidth to state.value.liveVideoHeight)
    }

    @Test fun closedAndReplacedCallsCannotUpdateTheScreenOrPlayReady() {
        events.onVideo(VideoCallEvent.Connected("udp"))
        assertEquals("udp", state.value.videoTransport)
        events.onVideo(VideoCallEvent.AudioLevel(30, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        active = false
        val before = state.value
        events.onVideo(VideoCallEvent.VideoFrame(320, 240))
        events.onVideo(VideoCallEvent.Connected("tcp"))
        assertSame(before, state.value)
        active = true
        state.value = MuseRoomsUiState()
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertEquals(1, chimes)
    }

    @Test fun cachedTargetsRequireMatchingOwnerVmAndAge() {
        val target = LinkCoordinator.CachedVmTarget("a", "one", "", "", 10L)
        assertTrue(target.usableBy("a", null, 10L))
        assertTrue(target.usableBy("a", "one", 10L))
        assertFalse(target.usableBy("a", "two", 10L))
        assertFalse(target.usableBy("b", "one", 10L))
        assertFalse(target.usableBy("a", "one", 10L + 25 * 60_000L))
    }

    @Test fun onlyTheFirstWordsCanBeAQuickAction() {
        var talk = 0
        var more = 0
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onTalk = { talk++ }, onMoreSaid = { more++ }) {}
        call.onVoice(VoiceCallEvent.UserTranscript("1", "今日の天気は"))
        // Muse may say a word before it runs the command.
        call.onVoice(VoiceCallEvent.TranscriptDelta("r", "はい"))
        assertEquals(1 to 0, talk to more)
        call.onVoice(VoiceCallEvent.UserTranscript("2", "音量を下げて"))
        assertEquals(2 to 1, talk to more)
    }

    @Test fun anUnclearAnswerToMusesCallIsPassedOnAsNeither() {
        val answers = mutableListOf<Boolean?>()
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING, museCalling = true))
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onMuseAnswer = { answers += it }) {}
        listOf("もういいよ", "だめ").forEachIndexed { i, said -> call.onVoice(VoiceCallEvent.UserTranscript("$i", said)) }
        assertEquals(listOf(null, false), answers)
        // Not talk: nothing of it goes into the conversation.
        assertEquals("", state.value.transcriptText)
        call.onVoice(VoiceCallEvent.UserTranscript("2", "いいよ、どうした？"))
        assertEquals(true, answers.last())
        assertEquals("${USER_LINE}いいよ、どうした？", state.value.transcriptText.trim())
    }

    /** A call in progress, with what it did. */
    private class Talk(museCalling: Boolean = false, takesQuick: Boolean = false) {
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING, museCalling = museCalling))
        val did = mutableListOf<String>()
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onEndWord = { did += "end" }, onQuickAction = { did += "quick"; takesQuick },
            onMuseAnswer = { did += "answer $it" }) {}
        private var id = 0
        fun says(words: String) = call.onVoice(VoiceCallEvent.UserTranscript("u${id++}", words))
        fun muse(words: String) = call.onVoice(VoiceCallEvent.TranscriptDone("r${id++}", words))
        val shown get() = state.value.transcriptText
    }

    @Test fun wordsForAnotherChatAreTakenAtAnyPointButNotAsTheAnswerToMusesCall() {
        val asked = mutableListOf<String>()
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onChatWords = { asked += it; it == "メインに戻して" }) {}
        call.onVoice(VoiceCallEvent.UserTranscript("1", "今日の天気は"))
        val before = state.value.transcriptText
        call.onVoice(VoiceCallEvent.UserTranscript("2", "メインに戻して"))
        assertEquals(listOf("今日の天気は", "メインに戻して"), asked)
        assertEquals(before, state.value.transcriptText)
        state.value = state.value.copy(museCalling = true)
        call.onVoice(VoiceCallEvent.UserTranscript("3", "メインに戻して"))
        assertEquals(2, asked.size)
    }

    @Test fun aSoftEndWordEndsTheCallOnlyAsTheFirstThingSaid() {
        Talk().run { says("なんでもない"); assertEquals(listOf("quick", "end"), did); assertEquals("", shown) }
        Talk().run {
            says("明日の予定は？")
            says("キャンセル")
            assertFalse("end" in did)
            says("バイバイ")
            assertTrue("end" in did)
        }
    }

    @Test fun aQuickActionTheDeviceTookIsNotTalk() {
        Talk(takesQuick = true).run { says("止めて"); assertEquals(listOf("quick"), did); assertEquals("", shown) }
        // Not taken: the same words are an end word, others are talk.
        Talk().run { says("止めて"); assertEquals(listOf("quick", "end"), did) }
        Talk().run { says("次の曲"); assertEquals(listOf("quick"), did); assertEquals("${USER_LINE}次の曲", shown) }
    }

    @Test fun inAPhoneCallTheDeviceDoesNotGuessWhatEnds() {
        Talk().run {
            state.update { it.copy(phoneHeld = true) }
            says("終わり")
            assertEquals(listOf("quick"), did)
            assertEquals("Muse hears it and asks", "${USER_LINE}終わり", shown)
            says("切って")
            assertEquals(listOf("quick"), did)
            says("通話を切って")
            assertEquals(listOf("quick", "quick"), did)
            says("バイバイ")
            assertEquals(listOf("quick", "quick", "end"), did)
        }
    }

    @Test fun theAnswerToMusesCallIsNothingElse() {
        Talk(museCalling = true, takesQuick = true).run {
            says("大丈夫")
            says("止めて")
            assertTrue(did.none { it == "quick" || it == "end" })
        }
    }

    @Test fun silenceIsNoAnswerAndNoEnd() {
        Talk(museCalling = true).run { says(" "); assertTrue(did.none { it.startsWith("answer") }) }
        Talk().run { says(""); assertEquals(emptyList<String>(), did) }
    }

    @Test fun thinkingEndsInListening() {
        Talk().run {
            call.onVoice(VoiceCallEvent.WorkingChanged(true))
            assertEquals(CallPhase.THINKING, state.value.callPhase)
            call.onVoice(VoiceCallEvent.WorkingChanged(false))
            assertEquals(CallPhase.LISTENING, state.value.callPhase)
        }
    }

    @Test fun speakingOverMuseMakesItListen() {
        Talk().run {
            call.onVoice(VoiceCallEvent.TranscriptDelta("r", "今日は"))
            assertEquals(CallPhase.SPEAKING, state.value.callPhase)
            call.onVoice(VoiceCallEvent.PlaybackFlushed(listOf("r")))
            assertEquals(CallPhase.LISTENING, state.value.callPhase)
        }
    }

    @Test fun whatMuseWroteShowsUnlessItWasSaid() {
        Talk().run {
            muse("明日は晴れです")
            assertFalse(call.onMessage(ThreadMessages.Message("m1", "明日は晴れです")))
            assertTrue(call.onMessage(ThreadMessages.Message("m2", "地図を送りました")))
            assertEquals("明日は晴れです\n\n地図を送りました", shown)
        }
    }

    @Test fun wordsThatComeByTheChatCanOnlyEndTheTalk() {
        var ended = 0
        var ran = 0
        val call = CallCoordinator(state, { active }, CallSilenceTimer {}, onEndWord = { ended++ }, onQuickAction = { ran++; true },
            onChatWords = { ran++; true }, onMuseAnswer = { ran++ }) {}
        call.onVideo(VideoCallEvent.Connected("udp"))
        call.onHeard(ThreadMessages.Heard("次の曲", here = false), fromStart = true)
        call.onHeard(ThreadMessages.Heard("大丈夫", here = false), fromStart = true) // Not the first thing said.
        assertEquals(0, ended)
        call.onHeard(ThreadMessages.Heard("バイバイ", here = false), fromStart = true)
        assertEquals(1, ended)
        state.update { it.copy(museCalling = true) }
        call.onHeard(ThreadMessages.Heard("バイバイ", here = false), fromStart = true)
        active = false
        call.onHeard(ThreadMessages.Heard("バイバイ", here = false), fromStart = true)
        assertEquals(1, ended)
        assertEquals(0, ran)
        assertEquals("${USER_LINE}次の曲\n\n${USER_LINE}大丈夫", state.value.transcriptText)
    }

    @Test fun anAnswerIsNotTakenForTheFirstWordsWhenEarlierOnesMayBeMissing() {
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
        var ended = 0
        fun talk() = CallCoordinator(state, { true }, CallSilenceTimer {}, onEndWord = { ended++ }, onQuickAction = { false }, onChatWords = { false }, onMuseAnswer = {}) {}
        talk().onHeard(ThreadMessages.Heard("大丈夫", here = false), fromStart = false)
        assertEquals(0, ended)
        talk().onHeard(ThreadMessages.Heard("大丈夫", here = false), fromStart = true)
        assertEquals(1, ended)
        talk().onHeard(ThreadMessages.Heard("バイバイ", here = false), fromStart = false)
        assertEquals(2, ended)
    }

    @Test fun wordsThatArriveAfterTheCallDoNothing() {
        Talk(takesQuick = true).run {
            state.value = MuseRoomsUiState()
            says("止めて")
            assertEquals(emptyList<String>(), did)
        }
    }

    /** [say] is Muse's reply; how long the silence after it may last. */
    private fun waitsAfter(say: CallCoordinator.() -> Unit): Long {
        val timer = CallSilenceTimer(7_000L, 15_000L, 30_000L) {}
        CallCoordinator(MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING)), { true }, timer) {}.say()
        return (0L..60_000L step 1_000L).first { timer.expired(busy = false, nowMs = it) }
    }

    @Test fun aReplyThatEndsInAQuestionGivesMoreTimeToAnswer() {
        assertEquals(30_000L, waitsAfter { onVoice(VoiceCallEvent.TranscriptDone("r", "明日は何時に起こす？😊")) })
        assertEquals(15_000L, waitsAfter { onVoice(VoiceCallEvent.TranscriptDone("r", "7時に起こすね😊")) })
        // With video the words come by the chat only.
        assertEquals(30_000L, waitsAfter { onMessage(ThreadMessages.Message("m", "好きな曲を教えてね♪")) })
        assertEquals(15_000L, waitsAfter { onMessage(ThreadMessages.Message("m", "この曲にしたよ♪")) })
    }
}
