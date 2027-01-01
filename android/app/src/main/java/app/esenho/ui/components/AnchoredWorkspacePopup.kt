package app.esenho.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

internal val LocalImeBottomPx = staticCompositionLocalOf { 0 }

/**
 * Anchors the popup to the trigger bounds. The trigger must be wrapped in a small
 * layout (for example a Box) so the reported bounds are the trigger itself, not
 * the whole toolbar row.
 *
 * Placement order: above the trigger, below it when there is no room, then
 * clamped to the window (excluding active IME height). Horizontal alignment follows
 * the trigger edge that has room, so menus on the right edge never jump to the
 * opposite side.
 */
internal class AnchoredPositionProvider(
    private val gap: Int,
    private val margin: Int,
    private val imeBottomPx: Int = 0,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val usableHeight = (windowSize.height - imeBottomPx).coerceAtLeast(margin * 2 + 1)
        val maxY = (usableHeight - popupContentSize.height - margin).coerceAtLeast(margin)
        val above = anchorBounds.top - popupContentSize.height - gap
        val below = anchorBounds.bottom + gap
        val y =
            when {
                above >= margin && above <= maxY -> above
                below <= maxY -> below
                else -> above.coerceIn(margin, maxY)
            }
        val alignRight = layoutDirection == LayoutDirection.Rtl ||
            anchorBounds.right + popupContentSize.width > windowSize.width - margin
        val rawX =
            if (alignRight) anchorBounds.right - popupContentSize.width
            else anchorBounds.left
        return IntOffset(rawX.coerceIn(margin, maxX), y)
    }
}

@Composable
internal fun AnchoredWorkspacePopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    focusable: Boolean = true,
    respectAutoClose: Boolean = true,
    scrollContent: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val autoClose = if (respectAutoClose) LocalAutoClosePanels.current else true
    if (!autoClose || !dismissOnClickOutside) BackHandler { onDismiss() }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val windowMargin = 8.dp
    val gap = with(density) { 4.dp.roundToPx() }
    val margin = with(density) { windowMargin.roundToPx() }
    val imeBottomPx = maxOf(WindowInsets.ime.getBottom(density), LocalImeBottomPx.current)
    val imeBottomDp = with(density) { imeBottomPx.toDp() }
    val position = remember(gap, margin, imeBottomPx) { AnchoredPositionProvider(gap, margin, imeBottomPx) }
    val uiScale = LocalUiScale.current.coerceAtLeast(0.5f)
    val maxWidth = ((configuration.screenWidthDp / uiScale).dp - windowMargin * 2).coerceAtLeast(0.dp)
    val maxHeight = ((configuration.screenHeightDp / uiScale).dp - windowMargin * 2 - imeBottomDp).coerceAtLeast(120.dp)
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties =
            PopupProperties(
                // A focusable popup consumes outside touches even when click-outside
                // dismissal is disabled, which would block the canvas and toolbars.
                focusable = focusable && autoClose,
                dismissOnBackPress = true,
                dismissOnClickOutside = autoClose && dismissOnClickOutside,
            ),
    ) {
        Surface(
            // Apply window bounds before caller sizing so a requested width can
            // shrink with the window instead of laying out beyond its edges.
            modifier = Modifier.widthIn(max = maxWidth).heightIn(max = maxHeight).then(modifier),
            shape = RoundedCornerShape(WorkspaceStyle.PanelRadius),
            shadowElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            val scrollState = rememberScrollState()
            Column(
                // Keep the inset outside the scrolling viewport so controls do
                // not run under the rounded border while the content scrolls.
                Modifier.padding(contentPadding)
                    .then(if (scrollContent) Modifier.verticalScroll(scrollState) else Modifier),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = content,
            )
        }
    }
}
