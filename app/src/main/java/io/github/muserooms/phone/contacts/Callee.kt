package io.github.muserooms.phone.contacts

/** Someone the owner can call. [number] as written for reading; [kind] as in the contacts (mobile, home, work, other), or empty. */
data class Callee(val name: String, val number: String, val kind: String = "")

/** What may be dialled from here. Pure. */
internal object Dialing {
    /** The digits to dial for [number], with a leading + if it has one; null when it is no phone number. */
    fun digits(number: String): String? {
        val text = java.text.Normalizer.normalize(number, java.text.Normalizer.Form.NFKC).trim()
        // Codes with * and # change settings of the line; nobody asks for these here.
        if (text.any { !it.isDigit() && it !in "+-() ." } || text.lastIndexOf('+') > 0) return null
        val only = text.filter { it.isDigit() || it == '+' }
        return only.takeIf { it.count(Char::isDigit) in 3..15 }
    }

    /** Police, ambulance and the like: a mistake there costs others, so these are left to the phone itself. */
    fun isEmergency(digits: String) = digits.removePrefix("+") in EMERGENCY

    /** Everyone in [found] by each number, with those whose whole name is [query] first and alone. */
    fun choices(found: List<Contact>, query: String): List<Callee> {
        val exact = found.filter { ContactSearch.same(it.name, query) || ContactSearch.same(it.reading, query) }
        return exact.ifEmpty { found }.flatMap { c -> c.numbers.map { (number, kind) -> Callee(c.name, number, kind) } }
            .filter { digits(it.number)?.let(::isEmergency) == false }
    }

    /** Whose [number] it is among [found], or null. */
    fun owner(found: List<Contact>, number: String): Callee? = found.firstNotNullOfOrNull { c ->
        c.numbers.firstOrNull { ContactSearch.digits(it.first) == ContactSearch.digits(number) }?.let { Callee(c.name, it.first, it.second) }
    }

    private val EMERGENCY = setOf("110", "118", "119", "112", "911", "999", "000")
}
