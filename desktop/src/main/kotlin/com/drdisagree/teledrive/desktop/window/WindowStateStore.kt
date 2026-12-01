package com.drdisagree.teledrive.desktop.window

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

data class SavedWindowState(
    val position: WindowPosition,
    val size: DpSize,
    val maximized: Boolean
)

/**
 * Remembers the window's floating bounds and whether it was maximized. Bounds are only recorded
 * while floating, so un-maximizing after a restart returns to the size the user last chose.
 * Fullscreen is never restored.
 */
class WindowStateStore(directory: File) {

    private val file = File(directory, FILE_NAME)
    private var bounds: Rectangle? = null
    private var maximized = false

    fun load(): SavedWindowState? = runCatching {
        if (!file.exists()) return null
        val props = Properties().apply { file.inputStream().use(::load) }
        val x = props.getProperty(KEY_X)?.toIntOrNull() ?: return null
        val y = props.getProperty(KEY_Y)?.toIntOrNull() ?: return null
        val width = props.getProperty(KEY_WIDTH)?.toIntOrNull() ?: return null
        val height = props.getProperty(KEY_HEIGHT)?.toIntOrNull() ?: return null
        val loaded = Rectangle(x, y, width, height)
        bounds = loaded
        maximized = props.getProperty(KEY_MAXIMIZED).toBoolean()
        SavedWindowState(
            // A monitor that was unplugged since the last run would leave the window off-screen.
            position = if (isOnScreen(loaded)) {
                WindowPosition.Absolute(x.dp, y.dp)
            } else {
                WindowPosition.Aligned(Alignment.Center)
            },
            size = DpSize(width.dp, height.dp),
            maximized = maximized
        )
    }.getOrNull()

    fun record(state: WindowState) {
        when (state.placement) {
            WindowPlacement.Floating -> {
                maximized = false
                val position = state.position
                if (position is WindowPosition.Absolute && state.size.isSpecified) {
                    bounds = Rectangle(
                        position.x.value.toInt(),
                        position.y.value.toInt(),
                        state.size.width.value.toInt(),
                        state.size.height.value.toInt()
                    )
                }
            }

            WindowPlacement.Maximized -> maximized = true
            WindowPlacement.Fullscreen -> Unit
        }
    }

    fun save() {
        val current = bounds ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val props = Properties().apply {
                setProperty(KEY_X, current.x.toString())
                setProperty(KEY_Y, current.y.toString())
                setProperty(KEY_WIDTH, current.width.toString())
                setProperty(KEY_HEIGHT, current.height.toString())
                setProperty(KEY_MAXIMIZED, maximized.toString())
            }
            val temp = File(file.parentFile, "$FILE_NAME.tmp")
            temp.outputStream().use { props.store(it, null) }
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }
    }

    private fun isOnScreen(rect: Rectangle): Boolean = runCatching {
        // Require the title bar strip to be reachable so the window can still be dragged.
        val titleBar = Rectangle(rect.x, rect.y, rect.width, TITLE_BAR_HEIGHT)
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { device ->
            val visible = device.defaultConfiguration.bounds.intersection(titleBar)
            !visible.isEmpty && visible.width >= MIN_VISIBLE_WIDTH
        }
    }.getOrDefault(false)

    private companion object {
        const val FILE_NAME = "window.properties"
        const val KEY_X = "x"
        const val KEY_Y = "y"
        const val KEY_WIDTH = "width"
        const val KEY_HEIGHT = "height"
        const val KEY_MAXIMIZED = "maximized"
        const val TITLE_BAR_HEIGHT = 32
        const val MIN_VISIBLE_WIDTH = 100
    }
}
