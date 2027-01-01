package io.github.muserooms.music

import io.github.muserooms.music.bluetooth.BluetoothMusic

/** The player in use. The phone's music over Bluetooth is the only one so far. Only here is it known which it is. */
internal object Music : MusicPlayer by BluetoothMusic
