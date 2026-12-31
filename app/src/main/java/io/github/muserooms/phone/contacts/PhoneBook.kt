package io.github.muserooms.phone.contacts

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import android.util.Log
import io.github.muserooms.base.HandlerSteps

/**
 * The phone's contacts, to put a name to a number on the screen. Android's Bluetooth copies them here when the
 * phone connects (BluetoothPbapClient, hidden in the public SDK), if the owner allows it on the phone. Here for the call's card: names from
 * here do not go into the call history. Muse looks in the contacts only through [ContactList], when the owner allows it.
 * Everything runs on [worker], [onChange] too: the contacts changed. The copy takes a minute or two, and a call can come first.
 */
@SuppressLint("MissingPermission")
internal class PhoneBook(private val context: Context, private val worker: Handler, private val onChange: () -> Unit) {
    private var client: BluetoothProfile? = null
    private var phone: BluetoothDevice? = null
    private val copy = ContactsCopy(HandlerSteps { worker })

    /** They change many times a second during the copy. */
    private var telling = false
    private val changes = object : ContentObserver(worker) {
        override fun onChange(selfChange: Boolean) {
            if (telling) return
            telling = true
            worker.postDelayed({ telling = false; this@PhoneBook.onChange() }, TELL_MS)
        }
    }

    fun start() {
        runCatching { context.contentResolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, changes) }
            .onFailure { Log.w(TAG, "cannot follow the contacts: ${it.javaClass.simpleName}") }
        // Never answers where the device has no such profile.
        BluetoothAdapter.getDefaultAdapter()?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) { worker.post { client = proxy; askSoon() } }
            override fun onServiceDisconnected(profile: Int) { worker.post { client = null; askSoon() } }
        }, PBAP_CLIENT)
    }

    /** The phone that is connected for calls now, or null. */
    fun follow(now: BluetoothDevice?) {
        if (now == phone) return
        phone = now
        askSoon()
    }

    /** The name the contacts have for [number]; empty when there is none, or they are not here. */
    fun nameOf(number: String): String {
        if (number.isEmpty() || context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return ""
        return runCatching {
            context.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.onFailure { Log.w(TAG, "cannot look up a name: ${it.javaClass.simpleName}") }.getOrNull().orEmpty().trim()
    }

    /** Asks the phone that is connected now, when there is one and Android can. */
    private fun askSoon() = copy.from(client?.let { book -> phone?.let { AndroidBook(book, it) } })

    private class AndroidBook(private val book: BluetoothProfile, private val from: BluetoothDevice) : ContactsCopy.Book {
        private val type = book.javaClass
        override val idle get() = book.getConnectionState(from) == BluetoothProfile.STATE_DISCONNECTED
        override val undecided get() = type.getMethod("getConnectionPolicy", BluetoothDevice::class.java).invoke(book, from) == UNDECIDED
        override fun allow() = type.getMethod("setConnectionPolicy", BluetoothDevice::class.java, Int::class.javaPrimitiveType).invoke(book, from, ALLOWED) != false
        override fun connect() = type.getMethod("connect", BluetoothDevice::class.java).invoke(book, from) != false
    }

    private companion object {
        const val TAG = "MuseRoomsCall"
        const val TELL_MS = 1_000L
        /** BluetoothProfile.PBAP_CLIENT, hidden in the public SDK. */
        const val PBAP_CLIENT = 17
        /** BluetoothProfile.CONNECTION_POLICY_UNKNOWN and _ALLOWED, hidden too. */
        const val UNDECIDED = -1
        const val ALLOWED = 100
    }
}
