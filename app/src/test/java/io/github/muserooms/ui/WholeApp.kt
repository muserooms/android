package io.github.muserooms.ui

import android.app.Application
import android.app.KeyguardManager
import android.content.ComponentName
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.widget.WidgetControls
import java.io.File
import org.junit.runners.model.FrameworkMethod
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.internal.bytecode.InstrumentationConfiguration

/**
 * For tests that start the whole app: in an Android of their own, as the running app is kept in objects that
 * every other test would find started, too.
 */
open class WholeApp(testClass: Class<*>) : RobolectricTestRunner(testClass) {
    protected open val set get() = "whole.app."
    // Android is made anew for each set of packages to instrument; this one, which nobody has, only makes it another set.
    override fun createClassLoaderConfig(method: FrameworkMethod): InstrumentationConfiguration =
        InstrumentationConfiguration.Builder(super.createClassLoaderConfig(method)).addInstrumentedPackage(set).build()
}

/** An app that no other test has started before. */
class FirstStart(testClass: Class<*>) : WholeApp(testClass) {
    override val set get() = "first.start."
}

/** Where the whole app can start: what Robolectric has only by half is not there at all. */
internal fun placeForTheApp(): Application = RuntimeEnvironment.getApplication().also { app ->
    // Without a lock Robolectric calls back to nobody.
    shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
    // Android's Bluetooth, with the phone's music.
    shadowOf(app).declareComponentUnbindable(ComponentName("com.android.bluetooth", "com.android.bluetooth.avrcpcontroller.BluetoothMediaBrowserService"))
}

/** The running app is one for all tests: it gets its own, empty folder back. */
internal fun noMoreWidgets() {
    MuseRoomsRuntime.widgets.hideShown()
    MuseRoomsRuntime.widgets.load(File(RuntimeEnvironment.getApplication().filesDir, WidgetControls.FOLDER))
}
