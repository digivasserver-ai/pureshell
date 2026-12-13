package dev.lab.pureshell

import android.view.KeyEvent

/**
 * Android KeyEvent -> terminal byte sequence.
 *
 * Terminals do not receive characters, they receive bytes. A phone keyboard mostly
 * sends printable characters (handled by the IME), so this covers the special keys:
 * Ctrl chords, arrows, function keys, Home/End/PgUp/PgDn/Delete, Tab, Enter, Escape.
 *
 * Getting this wrong is the classic "terminal feels broken" symptom: arrows that move
 * nothing, Ctrl-C that does not interrupt, Backspace that deletes forward.
 */
internal object KeyEncoder {

    /** Ctrl+letter -> control byte, shared by the hardware path and the soft-keyboard Ctrl latch. 'A'..'Z' -> 0x01..0x1A, else null. */
    fun encodeCtrlLetter(c: Char): String? {
        val up = c.uppercaseChar()
        if (up !in 'A'..'Z') return null
        return ((up - 'A' + 1).toChar()).toString()
    }

    fun encode(keyCode: Int, e: KeyEvent): String? {
        // Ctrl+<letter> -> control code. Ctrl-A..Ctrl-Z map to 0x01..0x1A.
        if (e.isCtrlPressed && keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            val idx = keyCode - KeyEvent.KEYCODE_A
            return ((idx + 1).toChar()).toString()
        }
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_AT) return "\u0000"
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_LEFT_BRACKET) return "\u001b"
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_BACKSLASH) return "\u001c"
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_RIGHT_BRACKET) return "\u001d"
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_6) return "\u001e" // Ctrl-^
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_MINUS) return "\u001f" // Ctrl-_
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_2) return "\u0000"
        if (e.isCtrlPressed && keyCode == KeyEvent.KEYCODE_SPACE) return "\u0000"

        return when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "\r"
            KeyEvent.KEYCODE_TAB -> "\t"
            KeyEvent.KEYCODE_ESCAPE -> "\u001b"
            KeyEvent.KEYCODE_DEL -> "\u007f"          // DEL: the terminal's backspace
            KeyEvent.KEYCODE_FORWARD_DEL -> "\u001b[3~"
            KeyEvent.KEYCODE_DPAD_UP -> "\u001b[A"
            KeyEvent.KEYCODE_DPAD_DOWN -> "\u001b[B"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "\u001b[C"
            KeyEvent.KEYCODE_DPAD_LEFT -> "\u001b[D"
            KeyEvent.KEYCODE_MOVE_HOME -> "\u001b[H"
            KeyEvent.KEYCODE_MOVE_END -> "\u001b[F"
            KeyEvent.KEYCODE_PAGE_UP -> "\u001b[5~"
            KeyEvent.KEYCODE_PAGE_DOWN -> "\u001b[6~"
            KeyEvent.KEYCODE_INSERT -> "\u001b[2~"
            KeyEvent.KEYCODE_F1 -> "\u001bOP"
            KeyEvent.KEYCODE_F2 -> "\u001bOQ"
            KeyEvent.KEYCODE_F3 -> "\u001bOR"
            KeyEvent.KEYCODE_F4 -> "\u001bOS"
            KeyEvent.KEYCODE_F5 -> "\u001b[15~"
            KeyEvent.KEYCODE_F6 -> "\u001b[17~"
            KeyEvent.KEYCODE_F7 -> "\u001b[18~"
            KeyEvent.KEYCODE_F8 -> "\u001b[19~"
            KeyEvent.KEYCODE_F9 -> "\u001b[20~"
            KeyEvent.KEYCODE_F10 -> "\u001b[21~"
            KeyEvent.KEYCODE_F11 -> "\u001b[23~"
            KeyEvent.KEYCODE_F12 -> "\u001b[24~"
            KeyEvent.KEYCODE_SPACE -> if (e.isCtrlPressed) "\u0000" else " "
            else -> return null
        }
    }
}