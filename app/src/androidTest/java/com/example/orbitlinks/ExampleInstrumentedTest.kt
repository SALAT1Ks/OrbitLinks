package com.example.orbitlinks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitlinks.util.UrlHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.example.orbitlinks", appContext.packageName)
    }

    @Test
    fun buildLaunchUri_handlesGoogleAuthUserCleanly() {
        val gmail = UrlHelper.buildLaunchUri("mail.google.com/mail/u/0/?tab=rm#inbox", "work@gmail.com")
        assertEquals("https", gmail.scheme)
        assertEquals("mail.google.com", gmail.host)
        assertEquals("rm", gmail.getQueryParameter("tab"))
        assertEquals(listOf("work@gmail.com"), gmail.getQueryParameters("authuser"))
        assertEquals("inbox", gmail.fragment)

        val replaced = UrlHelper.buildLaunchUri(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&authuser=0",
            "1",
        )
        assertEquals("dQw4w9WgXcQ", replaced.getQueryParameter("v"))
        assertEquals(listOf("1"), replaced.getQueryParameters("authuser"))

        val nonGoogle = UrlHelper.buildLaunchUri("https://github.com/android?tab=repos", "1")
        assertNull(nonGoogle.getQueryParameter("authuser"))
        assertEquals("repos", nonGoogle.getQueryParameter("tab"))
    }
}
