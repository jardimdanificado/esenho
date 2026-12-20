package app.esenho.desktop

import androidx.compose.runtime.*
import app.esenho.ui.EditorShortcutKey
import app.esenho.ui.EditorShortcuts
import app.esenho.ui.EsenhoCanvasView
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent

/** Editor shortcuts stay scoped to its window and leave text editing commands with Compose. */
@Composable
fun DesktopShortcuts(canvas: EsenhoCanvasView?, onCommand: (String) -> Unit) {
    val command by rememberUpdatedState(onCommand)
    SideEffect {
        if (java.lang.Boolean.getBoolean("esenho.uiSmoke")) desktopUiTestCommand = onCommand
    }
    DisposableEffect(canvas) {
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val dispatcher =
            java.awt.KeyEventDispatcher { event ->
                if (
                    canvas == null ||
                        event.id != KeyEvent.KEY_PRESSED ||
                        !generateSequence(manager.activeWindow) { it.owner }
                            .any { it === canvas.editorWindow }
                )
                    false
                else {
                    val key = fromAwtKeyCode(event.keyCode) ?: return@KeyEventDispatcher false
                    val control = event.isControlDown || event.isMetaDown
                    val shift = event.isShiftDown
                    val alt = event.isAltDown
                    val action =
                        EditorShortcuts.resolveGlobal(key, control, shift, alt)
                            ?: if (canvas.hasEditorFocus) {
                                EditorShortcuts.resolveEditor(key, control, shift, alt)
                            } else {
                                null
                            }
                    if (action == null) false
                    else {
                        command(action)
                        event.consume()
                        true
                    }
                }
            }
        manager.addKeyEventDispatcher(dispatcher)
        onDispose { manager.removeKeyEventDispatcher(dispatcher) }
    }
}

private fun fromAwtKeyCode(code: Int): EditorShortcutKey? =
    when (code) {
        KeyEvent.VK_A -> EditorShortcutKey.A
        KeyEvent.VK_B -> EditorShortcutKey.B
        KeyEvent.VK_D -> EditorShortcutKey.D
        KeyEvent.VK_E -> EditorShortcutKey.E
        KeyEvent.VK_F -> EditorShortcutKey.F
        KeyEvent.VK_G -> EditorShortcutKey.G
        KeyEvent.VK_H -> EditorShortcutKey.H
        KeyEvent.VK_I -> EditorShortcutKey.I
        KeyEvent.VK_J -> EditorShortcutKey.J
        KeyEvent.VK_L -> EditorShortcutKey.L
        KeyEvent.VK_M -> EditorShortcutKey.M
        KeyEvent.VK_N -> EditorShortcutKey.N
        KeyEvent.VK_O -> EditorShortcutKey.O
        KeyEvent.VK_R -> EditorShortcutKey.R
        KeyEvent.VK_S -> EditorShortcutKey.S
        KeyEvent.VK_T -> EditorShortcutKey.T
        KeyEvent.VK_U -> EditorShortcutKey.U
        KeyEvent.VK_V -> EditorShortcutKey.V
        KeyEvent.VK_W -> EditorShortcutKey.W
        KeyEvent.VK_X -> EditorShortcutKey.X
        KeyEvent.VK_Y -> EditorShortcutKey.Y
        KeyEvent.VK_Z -> EditorShortcutKey.Z
        KeyEvent.VK_0, KeyEvent.VK_NUMPAD0 -> EditorShortcutKey.ZERO
        KeyEvent.VK_OPEN_BRACKET -> EditorShortcutKey.LEFT_BRACKET
        KeyEvent.VK_CLOSE_BRACKET -> EditorShortcutKey.RIGHT_BRACKET
        KeyEvent.VK_EQUALS -> EditorShortcutKey.EQUALS
        KeyEvent.VK_PLUS, KeyEvent.VK_ADD -> EditorShortcutKey.PLUS
        KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT -> EditorShortcutKey.MINUS
        KeyEvent.VK_F6 -> EditorShortcutKey.F6
        KeyEvent.VK_F7 -> EditorShortcutKey.F7
        KeyEvent.VK_F8 -> EditorShortcutKey.F8
        KeyEvent.VK_F9 -> EditorShortcutKey.F9
        KeyEvent.VK_TAB -> EditorShortcutKey.TAB
        KeyEvent.VK_DELETE -> EditorShortcutKey.DELETE
        KeyEvent.VK_BACK_SPACE -> EditorShortcutKey.BACKSPACE
        else -> null
    }
