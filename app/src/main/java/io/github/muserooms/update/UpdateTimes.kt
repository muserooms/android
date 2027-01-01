package io.github.muserooms.update

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** When a newer release installs by itself, as the owner set it, and the day it last did. */
internal class UpdateTimes {
    private val _on = MutableStateFlow(true)
    /** Whether it installs by itself every day at [hour]. */
    val on: StateFlow<Boolean> = _on
    private val _hour = MutableStateFlow(DEFAULT_HOUR)
    /** The hour (0-23) it installs at while [on]. */
    val hour: StateFlow<Int> = _hour
    private var prefs: SharedPreferences? = null

    /** The hour to install at now, or [OFF]. */
    val installsAt: Int get() = if (_on.value) _hour.value else OFF

    /** The day of the last install by itself, as [java.time.LocalDate] writes it. */
    var doneDay: String?
        get() = prefs?.getString(KEY_DAY, null)
        set(day) { prefs?.edit()?.putString(KEY_DAY, day)?.apply() }

    fun load(ctx: Context) {
        prefs = ctx.getSharedPreferences("app_update", Context.MODE_PRIVATE).also {
            _on.value = it.getBoolean(KEY_ON, true)
            _hour.value = it.getInt(KEY_HOUR, DEFAULT_HOUR).takeIf { h -> h in 0..23 } ?: DEFAULT_HOUR
        }
    }

    fun setOn(on: Boolean) {
        _on.value = on
        prefs?.edit()?.putBoolean(KEY_ON, on)?.apply()
    }

    fun setHour(hour: Int) {
        if (hour !in 0..23) return
        _hour.value = hour
        prefs?.edit()?.putInt(KEY_HOUR, hour)?.apply()
    }

    companion object {
        /** The hour until the owner picks another (or off). */
        const val DEFAULT_HOUR = 3
        const val OFF = -1
        private const val KEY_HOUR = "auto_hour"
        private const val KEY_ON = "auto_on"
        private const val KEY_DAY = "auto_day"
    }
}
