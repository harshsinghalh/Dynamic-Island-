package com.akira.island

import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.akira.island.island.IslandTheme
import com.akira.island.island.PreviewScene
import com.akira.island.voice.IslandSpecimen
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import com.akira.island.ui.MainActivity
import com.akira.island.voice.VoiceDemoActivity
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercise real activity startup, composition and drawing with Android's native software renderer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "en-rUS-w360dp-h780dp-normal-port-xhdpi")
class IslandRenderTest {
    @Test fun setup() = render(MainActivity::class.java, "setup")

    @Test fun demo() = render(VoiceDemoActivity::class.java, "voice")

    @Test fun player() = render(VoiceDemoActivity::class.java, "music", PreviewScene.MUSIC)
    @Test fun brief() = render(VoiceDemoActivity::class.java, "brief", PreviewScene.IDLE)
    @Test fun timer() = render(VoiceDemoActivity::class.java, "timer", PreviewScene.TIMER)

    private fun <T : ComponentActivity> render(type: Class<T>, name: String, scene: PreviewScene? = null) {
        val controller = Robolectric.buildActivity(type).setup()
        try {
            if (scene != null) {
                val preview = ComposeView(controller.get())
                preview.setContent {
                    IslandTheme {
                        Column(Modifier.fillMaxSize().background(Color(0xFF0E0E0F)).padding(16.dp)) {
                            IslandSpecimen(scene)
                        }
                    }
                }
                controller.get().setContentView(preview)
            }
            val window = controller.get().window.decorView
            shadowOf(Looper.getMainLooper()).idleFor(480, TimeUnit.MILLISECONDS)
            val image = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
            window.draw(Canvas(image))
            val colors = mutableSetOf<Int>()
            for (y in 0 until image.height step 9) for (x in 0 until image.width step 9) {
                colors += image.getPixel(x, y)
            }
            val folder = File(requireNotNull(System.getProperty("island.frames")))
            folder.mkdirs()
            File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (scene == PreviewScene.MUSIC) {
                // Scan between the two time labels for a run of the filled aqua playback rail.
                val longest = (image.height / 4 until image.height / 3).maxOf { y ->
                    var run = 0
                    var longestRun = 0
                    for (x in image.width * 3 / 10 until image.width * 7 / 10) {
                        val pixel = image.getPixel(x, y)
                        val aqua = android.graphics.Color.blue(pixel) >= 230 &&
                            android.graphics.Color.green(pixel) >= 185 && android.graphics.Color.red(pixel) < 165
                        run = if (aqua) run + 1 else 0
                        longestRun = maxOf(longestRun, run)
                    }
                    longestRun
                }
                assertTrue("Missing playback progress", longest > image.width / 14)
            }
            image.recycle()
            assertTrue("Blank or incomplete $name surface", colors.size > if (scene != null) 400 else 30)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
