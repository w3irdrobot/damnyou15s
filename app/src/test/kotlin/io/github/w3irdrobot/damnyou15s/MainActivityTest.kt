package io.github.w3irdrobot.damnyou15s

import android.view.WindowManager
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = DamnYouApplication::class)
class MainActivityTest {
    @Test
    fun keepsTheScreenAwakeWhileOpen() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val activity = controller.get()
            val flags = activity.window.attributes.flags
            assertNotEquals(0, flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } finally {
            controller
                .pause()
                .stop()
                .destroy()
        }
    }
}
