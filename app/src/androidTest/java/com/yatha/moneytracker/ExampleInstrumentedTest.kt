package com.yatha.moneytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {

    /**
     * Safety check: instrumented tests must run against the isolated test app (D-014), never
     * the real `com.yatha.moneytracker`. Gradle uninstalls the app under test after each run,
     * which would delete the user's expenses if this were the real app.
     */
    @Test
    fun testsRunAgainstTheIsolatedApp_notTheRealOne() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.yatha.moneytracker.isolated", appContext.packageName)
    }
}
