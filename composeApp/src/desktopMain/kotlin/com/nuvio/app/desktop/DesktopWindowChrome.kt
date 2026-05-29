package com.nuvio.app.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.nuvio_window_icon
import org.jetbrains.compose.resources.painterResource

private val ChromeBackground = Color(0xFF0D0D0D)
private val TitleBarHeight = 38.dp
private val CaptionButtonWidth = 46.dp
private val CaptionIconColor = Color(0xFFCFCFCF)
private val CaptionHoverColor = Color(0x1FFFFFFF)
private val CloseHoverColor = Color(0xFFE81123)
private val TitleTextColor = Color(0xFFE6E6E6)

/**
 * Wraps [content] in a custom dark title bar, replacing the native (white) Windows caption
 * so the window chrome matches Nuvio's near-black UI. The bar auto-hides while the window is
 * in fullscreen playback so video stays edge-to-edge.
 *
 * Must be called from the [androidx.compose.ui.window.Window] content scope (it relies on the
 * [FrameWindowScope] for window dragging and the live [ComposeWindow]).
 */
@Composable
fun FrameWindowScope.NuvioWindowChrome(
    windowState: WindowState,
    onCloseRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val placement = rememberWindowPlacement(window)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChromeBackground),
    ) {
        if (placement != WindowPlacement.Fullscreen) {
            NuvioTitleBar(
                windowState = windowState,
                maximized = placement == WindowPlacement.Maximized,
                onCloseRequest = onCloseRequest,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            content()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FrameWindowScope.NuvioTitleBar(
    windowState: WindowState,
    maximized: Boolean,
    onCloseRequest: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TitleBarHeight)
            .background(ChromeBackground),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WindowDraggableArea(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // Double-click to maximize/restore. Handled in the Final pass and without
                // consuming, so it never steals the press that WindowDraggableArea needs
                // (Main pass) to drag the window.
                .onPointerEvent(PointerEventType.Press, PointerEventPass.Final) { event ->
                    if (event.awtEventOrNull?.clickCount == 2) toggleMaximize(windowState)
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(Res.drawable.nuvio_window_icon),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Nuvio",
                    color = TitleTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        CaptionButton(glyph = CaptionGlyph.Minimize, label = "Minimize") { windowState.isMinimized = true }
        CaptionButton(
            glyph = if (maximized) CaptionGlyph.Restore else CaptionGlyph.Maximize,
            label = if (maximized) "Restore" else "Maximize",
        ) {
            toggleMaximize(windowState)
        }
        CaptionButton(glyph = CaptionGlyph.Close, label = "Close", isClose = true, onClick = onCloseRequest)
    }
}

private enum class CaptionGlyph { Minimize, Maximize, Restore, Close }

@Composable
private fun CaptionButton(
    glyph: CaptionGlyph,
    label: String,
    isClose: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val background = when {
        !hovered -> Color.Transparent
        isClose -> CloseHoverColor
        else -> CaptionHoverColor
    }
    val iconColor = if (isClose && hovered) Color.White else CaptionIconColor
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(CaptionButtonWidth)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics { contentDescription = label }
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(10.dp)) {
            val stroke = 1.dp.toPx()
            val w = size.width
            val h = size.height
            when (glyph) {
                CaptionGlyph.Minimize ->
                    drawLine(iconColor, Offset(0f, h / 2f), Offset(w, h / 2f), stroke)

                CaptionGlyph.Maximize ->
                    drawRect(iconColor, topLeft = Offset(0f, 0f), size = Size(w, h), style = Stroke(stroke))

                CaptionGlyph.Restore -> {
                    val d = w * 0.25f
                    drawRect(
                        color = iconColor,
                        topLeft = Offset(0f, d),
                        size = Size(w - d, h - d),
                        style = Stroke(stroke),
                    )
                    // Visible top/right edges of the square behind the front one.
                    drawLine(iconColor, Offset(d, d), Offset(d, 0f), stroke)
                    drawLine(iconColor, Offset(d, 0f), Offset(w, 0f), stroke)
                    drawLine(iconColor, Offset(w, 0f), Offset(w, h - d), stroke)
                    drawLine(iconColor, Offset(w, h - d), Offset(w - d, h - d), stroke)
                }

                CaptionGlyph.Close -> {
                    drawLine(iconColor, Offset(0f, 0f), Offset(w, h), stroke)
                    drawLine(iconColor, Offset(0f, h), Offset(w, 0f), stroke)
                }
            }
        }
    }
}

private fun toggleMaximize(windowState: WindowState) {
    windowState.placement =
        if (windowState.placement == WindowPlacement.Maximized) {
            WindowPlacement.Floating
        } else {
            WindowPlacement.Maximized
        }
}

@Composable
private fun rememberWindowPlacement(window: ComposeWindow): WindowPlacement {
    var placement by remember(window) { mutableStateOf(window.placement) }
    LaunchedEffect(window) {
        while (true) {
            placement = window.placement
            delay(200)
        }
    }
    return placement
}

/**
 * Best-effort native polish applied once after the window is realized: enables the dark
 * immersive caption hint and Windows 11 rounded corners. All calls are guarded; failures are
 * logged and ignored (older Windows, non-Windows, or missing dwmapi).
 */
object WindowsChromePolish {
    private const val S_OK = 0
    // Dark caption attribute: index 20 on Win10 2004+/Win11, 19 on older Win10 (1809–1909).
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_PRE_20H1 = 19
    private const val DWMWA_BORDER_COLOR = 34
    private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWCP_ROUND = 2

    // COLORREF (0x00BBGGRR) matching the app background so the undecorated window's
    // 1px Win11 border blends in instead of using the system accent color.
    private const val BORDER_COLOR_DARK = 0x000D0D0D

    private interface Dwmapi : StdCallLibrary {
        fun DwmSetWindowAttribute(
            hwnd: Pointer,
            dwAttribute: Int,
            pvAttribute: IntByReference,
            cbAttribute: Int,
        ): Int
    }

    fun apply(window: ComposeWindow) {
        if (System.getProperty("os.name")?.contains("Windows", ignoreCase = true) != true) return
        runCatching {
            val hwnd = Native.getWindowPointer(window) ?: run {
                DesktopRuntimeLog.warn("window chrome polish skipped: null HWND")
                return
            }
            val dwm = Native.load("dwmapi", Dwmapi::class.java)

            // Dark caption hint; fall back to the pre-20H1 attribute index on older Win10.
            var darkHr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, IntByReference(1), 4)
            if (darkHr != S_OK) {
                darkHr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_PRE_20H1, IntByReference(1), 4)
            }
            val cornerHr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, IntByReference(DWMWCP_ROUND), 4)
            val borderHr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_BORDER_COLOR, IntByReference(BORDER_COLOR_DARK), 4)
            DesktopRuntimeLog.info(
                "window chrome polish hr: darkMode=$darkHr corner=$cornerHr border=$borderHr (0=S_OK)",
            )
        }.onFailure {
            DesktopRuntimeLog.warn("window chrome polish failed ${it::class.simpleName}:${it.message}")
        }
    }
}

/**
 * Clamps the undecorated window's *maximized* size to the current monitor's work area, so
 * maximizing no longer covers the Windows taskbar (undecorated AWT frames otherwise maximize to
 * full screen bounds). Re-clamps when the window moves to a monitor with different work-area
 * insets. [install] returns a cleanup function that detaches the listener.
 *
 * Note: fullscreen playback uses `WindowPlacement.Fullscreen`, which bypasses `maximizedBounds`,
 * so video still goes truly edge-to-edge.
 */
object WindowsMaximizeFix {
    fun install(window: ComposeWindow): () -> Unit {
        if (System.getProperty("os.name")?.contains("Windows", ignoreCase = true) != true) return {}

        var applied: Rectangle? = null
        fun updateMaximizedBounds() {
            runCatching {
                val gc = window.graphicsConfiguration ?: return
                val bounds = gc.bounds
                val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
                val workArea = Rectangle(
                    bounds.x + insets.left,
                    bounds.y + insets.top,
                    bounds.width - insets.left - insets.right,
                    bounds.height - insets.top - insets.bottom,
                )
                if (workArea != applied) {
                    window.maximizedBounds = workArea
                    applied = workArea
                    DesktopRuntimeLog.info("maximize clamp workArea=$workArea")
                }
            }.onFailure {
                DesktopRuntimeLog.warn("maximize clamp failed ${it::class.simpleName}:${it.message}")
            }
        }

        updateMaximizedBounds()
        val listener = object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent?) = updateMaximizedBounds()
            override fun componentResized(e: ComponentEvent?) = updateMaximizedBounds()
        }
        window.addComponentListener(listener)
        return { window.removeComponentListener(listener) }
    }
}
