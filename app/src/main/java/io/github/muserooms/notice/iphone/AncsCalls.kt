package io.github.muserooms.notice.iphone

/** Hears from [AncsRouter] what the phone's notifications tell of its calls. An id stands for one call as long as it lasts. */
internal interface AncsCalls {
    /** [name] and [detail] as the phone shows them; may be empty. */
    fun rings(id: Any, name: String, detail: String)
    fun talks(id: Any)
    fun ended(id: Any)
    /** The link broke, and may return soon: what is known now counts until the new link tells of a call, or [dropAged]. */
    fun age()
    fun dropAged()
    /** The link is gone, and what was known with it. */
    fun clear()
}
