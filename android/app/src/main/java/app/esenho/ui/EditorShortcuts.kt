package app.esenho.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * Pure key-to-command mapping shared by Android (physical keyboards) and Desktop.
 * Contains no Android or AWT imports so it can be reused directly by desktop builds.
 */
object EditorShortcuts {
    /**
     * Global shortcuts that are safe to handle even when a text field may have focus
     * (file operations and panel function keys).
     */
    fun resolveGlobal(
        key: EditorShortcutKey,
        ctrlOrMeta: Boolean,
        shift: Boolean,
        alt: Boolean,
    ): String? {
        if (alt) return null
        return when {
            ctrlOrMeta && !shift ->
                when (key) {
                    EditorShortcutKey.S -> "save"
                    EditorShortcutKey.O -> "open"
                    EditorShortcutKey.N -> "new"
                    EditorShortcutKey.E -> "export"
                    else -> null
                }
            !ctrlOrMeta && !shift ->
                when (key) {
                    EditorShortcutKey.F6 -> "layers"
                    EditorShortcutKey.F7 -> "color"
                    EditorShortcutKey.F8 -> "brushes"
                    EditorShortcutKey.F9 -> "filters"
                    else -> null
                }
            else -> null
        }
    }

    /**
     * Canvas/editor shortcuts that should only fire when text input is not capturing keys.
     */
    fun resolveEditor(
        key: EditorShortcutKey,
        ctrlOrMeta: Boolean,
        shift: Boolean,
        alt: Boolean,
    ): String? {
        if (ctrlOrMeta && !alt) {
            return when (key) {
                EditorShortcutKey.Z -> if (shift) "redo" else "undo"
                EditorShortcutKey.Y -> if (!shift) "redo" else null
                EditorShortcutKey.A -> if (!shift) "selectAll" else null
                EditorShortcutKey.D -> if (!shift) "clearSelection" else null
                EditorShortcutKey.I -> if (shift) "invertSelection" else null
                EditorShortcutKey.T -> if (!shift) "transform" else null
                EditorShortcutKey.J -> if (!shift) "layerDuplicate" else null
                EditorShortcutKey.E -> if (shift) "layerMergeDown" else null
                EditorShortcutKey.N -> if (shift) "layerNew" else null
                EditorShortcutKey.LEFT_BRACKET -> if (!shift) "layerMoveDown" else null
                EditorShortcutKey.RIGHT_BRACKET -> if (!shift) "layerMoveUp" else null
                EditorShortcutKey.EQUALS, EditorShortcutKey.PLUS -> "zoomIn"
                EditorShortcutKey.MINUS -> if (!shift) "zoomOut" else null
                EditorShortcutKey.ZERO -> if (!shift) "resetView" else null
                else -> null
            }
        }
        if (ctrlOrMeta || alt) return null
        return when (key) {
            // Tools
            EditorShortcutKey.B -> if (!shift) "brush" else null
            EditorShortcutKey.E -> if (!shift) "eraser" else null
            EditorShortcutKey.S -> if (!shift) "smudge" else null
            EditorShortcutKey.G -> if (!shift) "fill" else null
            EditorShortcutKey.I -> if (!shift) "eyedropper" else null
            EditorShortcutKey.L -> if (!shift) "lassoFill" else null
            EditorShortcutKey.U -> if (!shift) "line" else null
            EditorShortcutKey.R -> if (!shift) "rectangle" else null
            EditorShortcutKey.O -> if (!shift) "ellipse" else null
            EditorShortcutKey.M -> if (!shift) "selectRect" else null
            EditorShortcutKey.W -> if (!shift) "selectWand" else null
            EditorShortcutKey.V -> if (!shift) "transform" else null
            EditorShortcutKey.H -> if (!shift) "pan" else null

            // Brush size and opacity
            EditorShortcutKey.LEFT_BRACKET -> if (shift) "brushOpacityDown" else "brushSizeDown"
            EditorShortcutKey.RIGHT_BRACKET -> if (shift) "brushOpacityUp" else "brushSizeUp"

            // Color swap
            EditorShortcutKey.X -> if (!shift) "swapColor" else null

            // Canvas view & transform
            EditorShortcutKey.ZERO -> if (!shift) "resetView" else null
            EditorShortcutKey.EQUALS, EditorShortcutKey.PLUS -> "zoomIn"
            EditorShortcutKey.MINUS -> if (!shift) "zoomOut" else null
            EditorShortcutKey.F -> if (shift) "flipCanvasV" else "flipCanvasH"

            // Workspace panels
            EditorShortcutKey.TAB -> if (!shift) "toggleTools" else null

            // Selection / layer deletion
            EditorShortcutKey.DELETE, EditorShortcutKey.BACKSPACE ->
                if (!shift) "clearSelectionOrLayer" else null

            else -> null
        }
    }

    fun resolveAll(
        key: EditorShortcutKey,
        ctrlOrMeta: Boolean,
        shift: Boolean,
        alt: Boolean,
    ): String? =
        resolveGlobal(key, ctrlOrMeta, shift, alt)
            ?: resolveEditor(key, ctrlOrMeta, shift, alt)

    fun fromComposeKey(key: Key): EditorShortcutKey? =
        when (key) {
            Key.A -> EditorShortcutKey.A
            Key.B -> EditorShortcutKey.B
            Key.D -> EditorShortcutKey.D
            Key.E -> EditorShortcutKey.E
            Key.F -> EditorShortcutKey.F
            Key.G -> EditorShortcutKey.G
            Key.H -> EditorShortcutKey.H
            Key.I -> EditorShortcutKey.I
            Key.J -> EditorShortcutKey.J
            Key.L -> EditorShortcutKey.L
            Key.M -> EditorShortcutKey.M
            Key.N -> EditorShortcutKey.N
            Key.O -> EditorShortcutKey.O
            Key.R -> EditorShortcutKey.R
            Key.S -> EditorShortcutKey.S
            Key.T -> EditorShortcutKey.T
            Key.U -> EditorShortcutKey.U
            Key.V -> EditorShortcutKey.V
            Key.W -> EditorShortcutKey.W
            Key.X -> EditorShortcutKey.X
            Key.Y -> EditorShortcutKey.Y
            Key.Z -> EditorShortcutKey.Z
            Key.Zero, Key.NumPad0 -> EditorShortcutKey.ZERO
            Key.LeftBracket -> EditorShortcutKey.LEFT_BRACKET
            Key.RightBracket -> EditorShortcutKey.RIGHT_BRACKET
            Key.Equals, Key.NumPadEquals -> EditorShortcutKey.EQUALS
            Key.Plus, Key.NumPadAdd -> EditorShortcutKey.PLUS
            Key.Minus, Key.NumPadSubtract -> EditorShortcutKey.MINUS
            Key.F6 -> EditorShortcutKey.F6
            Key.F7 -> EditorShortcutKey.F7
            Key.F8 -> EditorShortcutKey.F8
            Key.F9 -> EditorShortcutKey.F9
            Key.Tab -> EditorShortcutKey.TAB
            Key.Delete -> EditorShortcutKey.DELETE
            Key.Backspace -> EditorShortcutKey.BACKSPACE
            else -> null
        }

    fun dispatchComposeGlobal(event: KeyEvent, onCommand: (String) -> Unit): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val key = fromComposeKey(event.key) ?: return false
        val action =
            resolveGlobal(
                key = key,
                ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed,
                shift = event.isShiftPressed,
                alt = event.isAltPressed,
            ) ?: return false
        onCommand(action)
        return true
    }

    fun dispatchComposeEditor(event: KeyEvent, onCommand: (String) -> Unit): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val key = fromComposeKey(event.key) ?: return false
        val action =
            resolveEditor(
                key = key,
                ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed,
                shift = event.isShiftPressed,
                alt = event.isAltPressed,
            ) ?: return false
        onCommand(action)
        return true
    }
}

enum class EditorShortcutKey {
    A, B, D, E, F, G, H, I, J, L, M, N, O, R, S, T, U, V, W, X, Y, Z,
    ZERO,
    LEFT_BRACKET, RIGHT_BRACKET,
    EQUALS, PLUS, MINUS,
    F6, F7, F8, F9,
    TAB,
    DELETE, BACKSPACE,
}
