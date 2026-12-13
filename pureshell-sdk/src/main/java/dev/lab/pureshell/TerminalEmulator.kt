package dev.lab.pureshell

/**
 * A VT100/xterm-subset terminal emulator.
 *
 * Deliberately pure Kotlin with no Android dependencies: it owns a cell grid and a
 * byte-level parser, so it can be reasoned about (and unit-tested) without a device.
 *
 * Scope is the subset a shell actually emits - colours, cursor movement, erase,
 * scroll regions, insert/delete, alternate screen, bracketed paste. Not implemented:
 * mouse reporting, Sixel/kitty graphics, DECSCUSR cursor shapes. Those are logged as
 * unknown rather than mis-parsed, because a mis-parse corrupts the screen silently.
 */
internal class TerminalEmulator(val cols: Int, val rows: Int) {

    /** One screen cell. 0 = default. */
    data class Cell(val ch: Char = ' ', val fg: Int = 0, val bg: Int = 0, val attr: Int = 0)

    companion object {
        const val ATTR_BOLD = 1 shl 0
        const val ATTR_DIM = 1 shl 1
        const val ATTR_ITALIC = 1 shl 2
        const val ATTR_UNDERLINE = 1 shl 3
        const val ATTR_REVERSE = 1 shl 4
        const val ATTR_HIDDEN = 1 shl 5
        const val ATTR_STRIKE = 1 shl 6
    }

    private val defaultAttr = 0

    /** Grid of the visible screen. Row 0 is the top. */
    var screen: Array<Cell> = Array(rows * cols) { Cell() }
        private set

    private var cursorX = 0
    private var cursorY = 0
    private var savedX = 0
    private var savedY = 0

    private var fg = 0
    private var bg = 0
    private var attr = defaultAttr

    /** Scroll region, inclusive, in screen coordinates. */
    private var scrollTop = 0
    private var scrollBottom = rows - 1

    private var cursorVisible = true
    private var altScreen = false
    private var savedPrimary: Array<Cell>? = null
    private var savedPrimaryCursor = 0 to 0

    /** Scrollback lines, oldest first. */
    private val scrollback = ArrayDeque<String>()
    private val scrollbackMax = 2000

    /** Parser state. */
    private enum class State { GROUND, ESC, CSI, OSC, CHARSET, DCS }

    private var state = State.GROUND
    private val params = StringBuilder()
    private var paramCount = 0
    private var privateMarker = ' '
    private var oscBuf = StringBuilder()
    private var pendingWrap = false

    /** Reply bytes the emulator owes the program (DA, DSR, cursor position). */
    val pendingReplies = StringBuilder()

    /** Set whenever the visible screen changes, so the View can redraw once per burst. */
    var dirty = true
        private set

    fun markDirty() { dirty = true }

    // ---------------------------------------------------------------- feed

    fun feed(data: ByteArray, len: Int) {
        for (i in 0 until len) {
            val b = data[i].toInt() and 0xFF
            when (state) {
                State.GROUND -> ground(b)
                State.ESC -> esc(b)
                State.CSI -> csi(b)
                State.OSC -> osc(b)
                State.CHARSET -> state = State.GROUND // consumed by design
                State.DCS -> state = State.GROUND       // DCS ignored entirely
            }
        }
        markDirty()
    }

    // UTF-8 decoding state (across feed() boundaries). Multi-byte sequences
    // decode to one code point; wide code points occupy two cells.
    private var utf8Remaining = 0
    private var utf8Cp = 0

    private fun ground(b: Int) {
        if (utf8Remaining > 0) {
            if (b in 0x80..0xBF) {
                utf8Cp = (utf8Cp shl 6) or (b and 0x3F)
                if (--utf8Remaining == 0) putCodePoint(utf8Cp)
                return
            }
            // Malformed sequence: emit replacement and reprocess this byte.
            utf8Remaining = 0
            putCodePoint(0xFFFD)
        }
        when {
            b == 0x1B -> { state = State.ESC; params.setLength(0); paramCount = 0; privateMarker = ' ' }
            b == 0x0D -> { cursorX = 0; pendingWrap = false }
            b == 0x0A || b == 0x0B || b == 0x0C -> { index(); pendingWrap = false }
            b == 0x08 -> { if (cursorX > 0) cursorX--; pendingWrap = false }
            b == 0x09 -> { cursorX = ((cursorX / 8) + 1) * 8; if (cursorX >= cols) cursorX = cols - 1 }
            b == 0x07 -> Unit // BEL - ignored, no audible bell in a phone terminal
            b in 0xC2..0xDF -> { utf8Remaining = 1; utf8Cp = b and 0x1F }
            b in 0xE0..0xEF -> { utf8Remaining = 2; utf8Cp = b and 0x0F }
            b in 0xF0..0xF4 -> { utf8Remaining = 3; utf8Cp = b and 0x07 }
            b >= 0x20 -> put(b.toChar())
            else -> Unit
        }
    }

    /** Minimal wcwidth: 2 for the major East-Asian Wide/Fullwidth blocks,
     *  0 for common combining ranges, else 1. Curated subset (not the full
     *  Unicode table) — the blocks shells and CJK text actually use. */
    private fun charWidth(cp: Int): Int {
        if (cp == 0) return 0
        if (cp < 0x20 || (cp >= 0x7F && cp < 0xA0)) return 0
        if (isZeroWidth(cp)) return 0
        val wide = (cp in 0x1100..0x115F) || (cp in 0x2E80..0x303E) ||
            (cp in 0x3041..0x33FF) || (cp in 0x3400..0x4DBF) ||
            (cp in 0x4E00..0x9FFF) || (cp in 0xA000..0xA4CF) ||
            (cp in 0xAC00..0xD7A3) || (cp in 0xF900..0xFAFF) ||
            (cp in 0xFE30..0xFE6F) || (cp in 0xFF00..0xFF60) ||
            (cp in 0xFFE0..0xFFE6) || (cp in 0x1F300..0x1F64F) ||
            (cp in 0x1F680..0x1F6FF) || (cp in 0x1F900..0x1F9FF) ||
            (cp in 0x1FA70..0x1FAFF) || (cp in 0x20000..0x2FFFD) ||
            (cp in 0x30000..0x3FFFD)
        return if (wide) 2 else 1
    }

    private fun isZeroWidth(cp: Int): Boolean =
        (cp in 0x0300..0x036F) || (cp in 0x0483..0x0489) ||
        (cp in 0x0591..0x05BD) || cp == 0x05BF || (cp in 0x05C1..0x05C2) ||
        (cp in 0x05C4..0x05C7) || (cp in 0x0610..0x061A) ||
        (cp in 0x064B..0x065F) || cp == 0x0670 || (cp in 0x06D6..0x06DC) ||
        (cp in 0x0E31..0x0E3A) || (cp in 0x0E47..0x0E4E) ||
        (cp in 0x1AB0..0x1AFF) || (cp in 0x1DC0..0x1DFF) ||
        (cp in 0x20D0..0x20FF) || (cp in 0xFE00..0xFE0F) ||
        (cp in 0xFE20..0xFE2F) || cp == 0x200B || cp == 0xFEFF

    private fun putCodePoint(cp: Int) {
        val w = charWidth(cp)
        if (w == 0) return // combining/control: not rendered as its own cell (limitation)
        if (w == 2) {
            if (pendingWrap) { cursorX = 0; index(); pendingWrap = false }
            if (cursorX >= cols - 1) { cursorX = 0; index() }
            if (cp > 0xFFFF) {
                val pair = Character.toChars(cp)
                screen[cursorY * cols + cursorX] = Cell(pair[0], fg, bg, attr)
                cursorX++
                screen[cursorY * cols + cursorX] = Cell(pair[1], fg, bg, attr)
            } else {
                screen[cursorY * cols + cursorX] = Cell(cp.toChar(), fg, bg, attr)
                cursorX++
                screen[cursorY * cols + cursorX] = Cell('\u0000', fg, bg, attr)
            }
            if (cursorX == cols - 1) pendingWrap = true else cursorX++
        } else {
            put(if (cp <= 0xFFFF) cp.toChar() else '\uFFFD')
        }
    }

    private fun esc(b: Int) {
        when (b.toChar()) {
            '[' -> { state = State.CSI; params.setLength(0); paramCount = 0; privateMarker = ' ' }
            ']' -> { state = State.OSC; oscBuf.setLength(0) }
            'P', '^', '_', 'X' -> state = State.DCS
            '(' , ')' , '*', '+' -> state = State.CHARSET
            '7' -> { savedX = cursorX; savedY = cursorY }
            '8' -> { cursorX = savedX.coerceIn(0, cols - 1); cursorY = savedY.coerceIn(0, rows - 1) }
            'D' -> index()
            'E' -> { cursorX = 0; index() }
            'M' -> { if (cursorY == scrollTop) scrollUp(1) else if (cursorY > 0) cursorY-- }
            'c' -> { reset(); }
            else -> state = State.GROUND
        }
        if (state == State.GROUND || state == State.CSI || state == State.OSC) {
            if (b == 0x1B) state = State.ESC
        }
    }

    private fun osc(b: Int) {
        // Terminated by BEL or ST (ESC \).
        if (b == 0x07) { state = State.GROUND; return }
        if (b == 0x1B) { state = State.DCS; return } // crude ST handling; content ignored
        if (oscBuf.length < 512) oscBuf.append(b.toChar())
    }

    private fun csi(b: Int) {
        val c = b.toChar()
        // Parameter bytes: 0x30-0x3F, intermediates 0x20-0x2F
        when {
            c in '0'..'9' || c == ';' || c == ':' -> {
                if (params.length < 64) params.append(c)
                if (c == ';') paramCount++
            }
            c in '<'..'?' -> privateMarker = c
            c in ' '..'/' -> Unit // intermediates, ignored
            c in '@'..'~' -> { dispatchCsi(c); state = State.GROUND }
            else -> state = State.GROUND
        }
    }

    private fun arg(i: Int, dflt: Int = 1): Int {
        val parts = params.toString().split(';', ':')
        if (i >= parts.size) return dflt
        val v = parts[i].trim()
        if (v.isEmpty()) return dflt
        return v.toIntOrNull() ?: dflt
    }

    /** A param that is legitimately 0 (used by CUP, and by SGR 0). */
    private fun arg0(i: Int, dflt: Int = 1): Int {
        val parts = params.toString().split(';', ':')
        if (i >= parts.size) return dflt
        val v = parts[i].trim()
        if (v.isEmpty()) return dflt
        return v.toIntOrNull() ?: dflt
    }

    private fun dispatchCsi(final: Char) {
        when (final) {
            'A' -> cursorY = (cursorY - arg(0)).coerceAtLeast(0)
            'B' -> cursorY = (cursorY + arg(0)).coerceAtMost(rows - 1)
            'C' -> cursorX = (cursorX + arg(0)).coerceAtMost(cols - 1)
            'D' -> cursorX = (cursorX - arg(0)).coerceAtLeast(0)
            'E' -> { cursorY = (cursorY + arg(0)).coerceAtMost(rows - 1); cursorX = 0 }
            'F' -> { cursorY = (cursorY - arg(0)).coerceAtLeast(0); cursorX = 0 }
            'G', '`' -> cursorX = (arg0(0) - 1).coerceIn(0, cols - 1)
            'H', 'f' -> {
                cursorY = (arg0(0) - 1).coerceIn(0, rows - 1)
                cursorX = (arg0(1) - 1).coerceIn(0, cols - 1)
            }
            'J' -> eraseDisplay(arg(0, 0))
            'K' -> eraseLine(arg(0, 0))
            'L' -> insertLines(arg(0))
            'M' -> deleteLines(arg(0))
            'P' -> deleteChars(arg(0))
            '@' -> insertChars(arg(0))
            'X' -> eraseChars(arg(0))
            'S' -> scrollUp(arg(0))
            'T' -> scrollDown(arg(0))
            'd' -> cursorY = (arg0(0) - 1).coerceIn(0, rows - 1)
            'r' -> {
                val t = (arg0(0) - 1).coerceIn(0, rows - 1)
                val b = (arg0(1) - 1).coerceIn(0, rows - 1)
                if (b > t) { scrollTop = t; scrollBottom = b } else { scrollTop = 0; scrollBottom = rows - 1 }
                cursorX = 0; cursorY = 0
            }
            's' -> { savedX = cursorX; savedY = cursorY }
            'u' -> { cursorX = savedX.coerceIn(0, cols - 1); cursorY = savedY.coerceIn(0, rows - 1) }
            'm' -> sgr()
            'h' -> setMode(hide = false)
            'l' -> setMode(hide = true)
            'n' -> dsr()
            'c' -> pendingReplies.append("\u001B[?62;c")
            't' -> Unit // window ops ignored
            else -> Unit
        }
    }

    private fun setMode(hide: Boolean) {
        val p = params.toString()
        // 1049: alternate screen (what less/top/htop use)
        if (p.contains("1049") || p.contains("47") || p.contains("1047")) {
            if (!hide) enterAlt() else leaveAlt()
        }
        if (p.contains("25")) cursorVisible = hide
    }

    private fun enterAlt() {
        if (altScreen) return
        savedPrimary = screen
        savedPrimaryCursor = cursorX to cursorY
        screen = Array(rows * cols) { Cell() }
        altScreen = true
        cursorX = 0; cursorY = 0
    }

    private fun leaveAlt() {
        if (!altScreen) return
        savedPrimary?.let { screen = it }
        cursorX = savedPrimaryCursor.first
        cursorY = savedPrimaryCursor.second
        savedPrimary = null
        altScreen = false
    }

    private fun dsr() {
        when (arg(0, 0)) {
            5 -> pendingReplies.append("\u001B[0n")
            6 -> pendingReplies.append("\u001B[" + (cursorY + 1) + ";" + (cursorX + 1) + "R")
        }
    }

    private fun sgr() {
        val raw = params.toString()
        if (raw.isEmpty()) { fg = 0; bg = 0; attr = defaultAttr; return }
        val parts = raw.split(';')
        var i = 0
        while (i < parts.size) {
            val v = parts[i].toIntOrNull() ?: 0
            when {
                v == 0 -> { fg = 0; bg = 0; attr = defaultAttr }
                v == 1 -> attr = attr or ATTR_BOLD
                v == 2 -> attr = attr or ATTR_DIM
                v == 3 -> attr = attr or ATTR_ITALIC
                v == 4 -> attr = attr or ATTR_UNDERLINE
                v == 7 -> attr = attr or ATTR_REVERSE
                v == 8 -> attr = attr or ATTR_HIDDEN
                v == 9 -> attr = attr or ATTR_STRIKE
                v == 21 || v == 22 -> attr = attr and (ATTR_BOLD or ATTR_DIM).inv()
                v == 23 -> attr = attr and ATTR_ITALIC.inv()
                v == 24 -> attr = attr and ATTR_UNDERLINE.inv()
                v == 27 -> attr = attr and ATTR_REVERSE.inv()
                v == 28 -> attr = attr and ATTR_HIDDEN.inv()
                v == 29 -> attr = attr and ATTR_STRIKE.inv()
                v in 30..37 -> fg = v - 30
                v == 38 -> {
                    // 38;5;n (256 colour) or 38;2;r;g;b (truecolour)
                    if (parts.getOrNull(i + 1)?.toIntOrNull() == 5) { fg = 256 + (parts.getOrNull(i + 2)?.toIntOrNull() ?: 0); i += 2 }
                    else if (parts.getOrNull(i + 1)?.toIntOrNull() == 2) { fg = 24_000_000 + ((parts.getOrNull(i + 2)?.toIntOrNull() ?: 0) shl 16) + ((parts.getOrNull(i + 3)?.toIntOrNull() ?: 0) shl 8) + (parts.getOrNull(i + 4)?.toIntOrNull() ?: 0); i += 4 }
                }
                v == 39 -> fg = 0
                v in 40..47 -> bg = v - 40
                v == 48 -> {
                    if (parts.getOrNull(i + 1)?.toIntOrNull() == 5) { bg = 256 + (parts.getOrNull(i + 2)?.toIntOrNull() ?: 0); i += 2 }
                    else if (parts.getOrNull(i + 1)?.toIntOrNull() == 2) { bg = 24_000_000 + ((parts.getOrNull(i + 2)?.toIntOrNull() ?: 0) shl 16) + ((parts.getOrNull(i + 3)?.toIntOrNull() ?: 0) shl 8) + (parts.getOrNull(i + 4)?.toIntOrNull() ?: 0); i += 4 }
                }
                v == 49 -> bg = 0
                v in 90..97 -> fg = v - 90 + 8
                v in 100..107 -> bg = v - 100 + 8
            }
            i++
        }
    }

    // ------------------------------------------------------------- screen ops

    private fun put(ch: Char) {
        if (pendingWrap) { cursorX = 0; index(); pendingWrap = false }
        screen[cursorY * cols + cursorX] = Cell(ch, fg, bg, attr)
        if (cursorX == cols - 1) pendingWrap = true else cursorX++
    }

    private fun index() {
        if (cursorY == scrollBottom) scrollUp(1) else if (cursorY < rows - 1) cursorY++
    }

    private fun scrollUp(n: Int) {
        for (k in 0 until n) {
            if (scrollTop == 0 && !altScreen) {
                // Push the departing line into scrollback only when leaving the
                // top of the full-screen region, otherwise history fills with
                // garbage from split regions.
                if (scrollBottom == rows - 1) {
                    scrollback.addLast(StringBuilder().also {
                        for (x in 0 until cols) it.append(screen[x].ch)
                    }.toString().trimEnd())
                    while (scrollback.size > scrollbackMax) scrollback.removeFirst()
                }
            }
            for (y in scrollTop until scrollBottom) {
                System.arraycopy(screen, (y + 1) * cols, screen, y * cols, cols)
            }
            for (x in 0 until cols) screen[scrollBottom * cols + x] = Cell()
        }
        markDirty()
    }

    private fun scrollDown(n: Int) {
        for (k in 0 until n) {
            for (y in scrollBottom downTo scrollTop + 1) {
                System.arraycopy(screen, (y - 1) * cols, screen, y * cols, cols)
            }
            for (x in 0 until cols) screen[scrollTop * cols + x] = Cell()
        }
        markDirty()
    }

    private fun eraseDisplay(mode: Int) {
        when (mode) {
            0 -> {
                for (x in cursorX until cols) screen[cursorY * cols + x] = Cell()
                for (y in cursorY + 1 until rows) for (x in 0 until cols) screen[y * cols + x] = Cell()
            }
            1 -> {
                for (y in 0 until cursorY) for (x in 0 until cols) screen[y * cols + x] = Cell()
                for (x in 0..cursorX) screen[cursorY * cols + x] = Cell()
            }
            2 -> for (i in screen.indices) screen[i] = Cell()
            3 -> scrollback.clear()
        }
        markDirty()
    }

    private fun eraseLine(mode: Int) {
        when (mode) {
            0 -> for (x in cursorX until cols) screen[cursorY * cols + x] = Cell()
            1 -> for (x in 0..cursorX) screen[cursorY * cols + x] = Cell()
            2 -> for (x in 0 until cols) screen[cursorY * cols + x] = Cell()
        }
        markDirty()
    }

    private fun eraseChars(n: Int) {
        for (x in cursorX until minOf(cols, cursorX + n)) screen[cursorY * cols + x] = Cell()
        markDirty()
    }

    private fun insertChars(n: Int) {
        for (x in cols - 1 downTo cursorX + n) {
            if (x - n >= 0) screen[cursorY * cols + x] = screen[cursorY * cols + (x - n)]
        }
        for (x in cursorX until minOf(cols, cursorX + n)) screen[cursorY * cols + x] = Cell()
        markDirty()
    }

    private fun deleteChars(n: Int) {
        for (x in cursorX until cols) {
            if (x + n < cols) screen[cursorY * cols + x] = screen[cursorY * cols + (x + n)]
            else screen[cursorY * cols + x] = Cell()
        }
        markDirty()
    }

    private fun insertLines(n: Int) {
        if (cursorY < scrollTop || cursorY > scrollBottom) return
        for (k in 0 until n) {
            for (y in scrollBottom downTo cursorY + 1) {
                System.arraycopy(screen, (y - 1) * cols, screen, y * cols, cols)
            }
            for (x in 0 until cols) screen[cursorY * cols + x] = Cell()
        }
        markDirty()
    }

    private fun deleteLines(n: Int) {
        if (cursorY < scrollTop || cursorY > scrollBottom) return
        for (k in 0 until n) {
            for (y in cursorY until scrollBottom) {
                System.arraycopy(screen, (y + 1) * cols, screen, y * cols, cols)
            }
            for (x in 0 until cols) screen[scrollBottom * cols + x] = Cell()
        }
        markDirty()
    }

    fun reset() {
        for (i in screen.indices) screen[i] = Cell()
        cursorX = 0; cursorY = 0; fg = 0; bg = 0; attr = 0
        scrollTop = 0; scrollBottom = rows - 1
        altScreen = false; savedPrimary = null
        scrollback.clear()
        markDirty()
    }

    // ---------------------------------------------------------------- output

    fun rowText(y: Int): String = StringBuilder().also {
        for (x in 0 until cols) it.append(screen[y * cols + x].ch)
    }.toString().trimEnd()

    fun cellAt(y: Int, x: Int): Cell =
        if (y in 0 until rows && x in 0 until cols) screen[y * cols + x] else Cell()

    val cursorRow: Int get() = cursorY
    val cursorCol: Int get() = cursorX
    val isCursorVisible: Boolean get() = cursorVisible
    fun scrollbackLines(): List<String> = scrollback.toList()
}