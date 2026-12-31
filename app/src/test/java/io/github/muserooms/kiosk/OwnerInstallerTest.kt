package io.github.muserooms.kiosk

import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow

/** What may replace this app: nobody presses anything, so nothing but a newer one from the same maker. */
@RunWith(RobolectricTestRunner::class)
class OwnerInstallerTest {
    private val app = RuntimeEnvironment.getApplication()
    private val packages = shadowOf(app.packageManager)
    private val apk = File("/tmp/new.apk")
    private val ours = Signature("aa01")
    private val others = Signature("bb02")

    private fun info(name: String, version: Long, vararg signedBy: Signature) = PackageInfo().apply {
        packageName = name
        longVersionCode = version
        signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also { shadowOf(it).setSignatures(arrayOf(*signedBy)) }
    }

    private fun problem(candidate: PackageInfo?): String? {
        packages.installPackage(info(app.packageName, 10, ours))
        if (candidate != null) packages.setPackageArchiveInfo(apk.absolutePath, candidate)
        return OwnerInstaller(app).problem(apk)
    }

    @Test
    fun `a newer one with the same certificate is fine`() = assertNull(problem(info(app.packageName, 11, ours)))

    @Test
    fun `one signed by someone else is refused`() =
        assertEquals("signed with another certificate", problem(info(app.packageName, 11, others)))

    @Test
    fun `one signed by nobody is refused`() = assertEquals("signed with another certificate", problem(info(app.packageName, 11)))

    @Test
    fun `one more signer makes it another one`() =
        assertEquals("signed with another certificate", problem(info(app.packageName, 11, ours, others)))

    @Test
    fun `the same or an older version is refused`() {
        for (version in listOf(9L, 10L)) assertEquals("not a newer version code", problem(info(app.packageName, version, ours)))
    }

    @Test
    fun `another app is refused`() = assertEquals("another app (com.example.other)", problem(info("com.example.other", 11, ours)))

    @Test
    fun `what is no APK is refused`() = assertEquals("not an APK", problem(null))
}
