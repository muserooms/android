package io.github.muserooms.notice

import java.util.Locale

/** The App Stores to look an app up in: many apps are in the store of one country only. */
internal object AppStores {
    /** Lower-case country codes, the likeliest first: the language's, the place's by its [timeZone], and Apple's default. */
    fun near(locale: Locale, timeZone: String): List<String> {
        val place = runCatching { android.icu.util.TimeZone.getRegion(timeZone) }.getOrNull().orEmpty()
        return of(locale.country, place)
    }

    fun of(vararg countries: String): List<String> =
        (countries.map(String::lowercase).filter { it.matches(COUNTRY) } + DEFAULT).distinct()

    /** "001" is the region of a time zone without a country. */
    private val COUNTRY = Regex("[a-z]{2}")
    private const val DEFAULT = "us"
}
