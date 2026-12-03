package com.example

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name branding and launcher icon resources from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcherLabel = context.packageManager.getApplicationLabel(context.applicationInfo).toString()
        assertEquals("ISSAC TTM", context.getString(R.string.app_name))
        assertEquals("ISSAC TTM", launcherLabel)
        assertEquals("ISSAC TEAM TASK MANAGEMENT", context.getString(R.string.app_brand_full_name))
        assertTrue(context.getString(R.string.app_updates_subtitle).contains("ISSAC TEAM TASK MANAGEMENT"))

        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_issac_ttm_logo))
    }
}
