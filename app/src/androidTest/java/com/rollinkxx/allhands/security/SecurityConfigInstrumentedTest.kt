package com.rollinkxx.allhands.security

import android.content.pm.ApplicationInfo
import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** Guards the manifest and network security config shipped with the app. */
@RunWith(AndroidJUnit4::class)
class SecurityConfigInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun cleartextTrafficIsDisabledEverywhere() {
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("app.all-hands.dev"))
        assertFalse(
            NetworkSecurityPolicy.getInstance()
                .isCleartextTrafficPermitted("sandbox.prod-runtime.all-hands.dev"),
        )
    }

    @Test
    fun androidBackupIsDisabled() {
        val backupFlag = context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP
        assertEquals(0, backupFlag)
    }
}
