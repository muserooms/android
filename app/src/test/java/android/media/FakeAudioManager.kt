package android.media

/** The volumes of a device, kept in memory. Here, as only this package may make an [AudioManager]. */
class FakeAudioManager : AudioManager() {
    private val levels = mutableMapOf(STREAM_MUSIC to 10, STREAM_VOICE_CALL to 3)
    /** Muted music reads as 0, and setting a level ends the mute. */
    var musicMuted = false

    override fun getStreamVolume(stream: Int) = if (stream == STREAM_MUSIC && musicMuted) 0 else levels.getValue(stream)
    override fun setStreamVolume(stream: Int, index: Int, flags: Int) {
        if (stream == STREAM_MUSIC) musicMuted = false
        levels[stream] = index
    }
    override fun adjustStreamVolume(stream: Int, direction: Int, flags: Int) {
        if (stream == STREAM_MUSIC) musicMuted = if (direction == ADJUST_MUTE) true else if (direction == ADJUST_UNMUTE) false else musicMuted
    }
    override fun isStreamMute(stream: Int) = stream == STREAM_MUSIC && musicMuted
    override fun getStreamMaxVolume(stream: Int) = if (stream == STREAM_MUSIC) 15 else 5
    override fun getStreamMinVolume(stream: Int) = if (stream == STREAM_MUSIC) 0 else 1
    /** This device does not tell how loud a level is. */
    override fun getStreamVolumeDb(stream: Int, index: Int, device: Int) = Float.NaN
    /** Hidden in the public SDK. */
    @Suppress("unused") fun getLastAudibleStreamVolume(stream: Int) = levels.getValue(stream)
}
