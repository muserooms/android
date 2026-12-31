package io.github.muserooms.phone.nearby

/** Which Bluetooth profiles each device has connected, by its address in any case. A device is there while it has one. Pure. */
internal class ConnectedProfiles {
    private val profiles = HashMap<String, MutableSet<Int>>()

    /** [profile] came up or went down; whether the device still has one. */
    @Synchronized
    fun update(address: String, profile: Int, connected: Boolean): Boolean {
        val set = profiles.getOrPut(address.uppercase()) { HashSet() }
        if (connected) set.add(profile) else set.remove(profile)
        return set.isNotEmpty()
    }

    /** The device has exactly [still] connected; whether that is any. */
    @Synchronized
    fun replace(address: String, still: Set<Int>): Boolean {
        if (still.isEmpty()) profiles.remove(address.uppercase()) else profiles[address.uppercase()] = still.toHashSet()
        return still.isNotEmpty()
    }

    /** Nothing is connected any more; whether anything was. */
    @Synchronized
    fun clear(): Boolean = profiles.values.any { it.isNotEmpty() }.also { profiles.clear() }
}
