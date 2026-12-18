package dev.lab.pureshell

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

/**
 * Renders the [TerminalEmulator] grid and turns touches/keys into terminal input.
 *
 * Drawn cell-by-cell rather than as text: a shell session is dominated by short
 * coloured runs, and per-cell rectangles for runs of identical attributes are both
 * simpler and faster than building a SpannableString per row.
 */
class TerminalView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onInput(bytes: ByteArray)
        fun onSizeChanged(cols: Int, rows: Int)
    }

    var listener: Listener? = null
    private var emu: TerminalEmulator? = null

    /** One-shot soft-keyboard Ctrl latch: arm via the on-screen Ctrl button,
     *  the next single committed character is delivered as its control byte
     *  (e.g. 'c' -> 0x03). Hardware keyboards use KeyEncoder directly. */
    var ctrlLatched: Boolean = false

    fun sendControlByte(b: Byte) {
        ctrlLatched = false
        listener?.onInput(byteArrayOf(b))
    }

    fun sendCtrlC() = sendControlByte(0x03)

    init {
        // Without these the view can NEVER take focus, so the IME can never deliver
        // a keystroke: MainActivity's requestFocus() would silently fail and the
        // terminal would be read-only no matter what the user typed.
        isFocusable = true
        isFocusableInTouchMode = true
    }

    /** Tells the IME this view wants text (without it the soft keyboard never opens). */
    override fun onCheckIsTextEditor(): Boolean = true

    /**
     * Bridges the IME to the pty. A terminal wants the raw bytes the user typed, not
     * a composing buffer: commitText goes straight to the session, and backspace is
     * translated to DEL (0x7f), which is what a shell expects.
     */
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = EditorInfo.TYPE_CLASS_TEXT or
            EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        return object : BaseInputConnection(this, false) {
            // Composing text is what modern IMEs (Gboard, KeliBoard) send on EVERY
            // keystroke; only commitText arrives on space/enter. Ignoring it made the
            // terminal look dead while the user typed: the characters sat in an
            // invisible composing buffer. Forward the delta instead.
            private var composing = ""
            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val t = text?.toString() ?: return true
                if (t.startsWith(composing)) {
                    val delta = t.substring(composing.length)
                    if (delta.isNotEmpty()) listener?.onInput(delta.toByteArray(Charsets.UTF_8))
                } else {
                    // The IME rewrote the word: erase what we already sent, type the new one.
                    repeat(composing.length) { listener?.onInput(byteArrayOf(0x7f)) }
                    if (t.isNotEmpty()) listener?.onInput(t.toByteArray(Charsets.UTF_8))
                }
                composing = t
                return true
            }
            override fun finishComposingText(): Boolean {
                composing = ""
                return true
            }
            override fun sendKeyEvent(event: KeyEvent): Boolean =
                this@TerminalView.dispatchKeyEvent(event)
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                composing = ""
                if (ctrlLatched && text != null && text.length == 1) {
                    val ctrl = KeyEncoder.encodeCtrlLetter(text[0])
                    ctrlLatched = false
                    if (ctrl != null) {
                        listener?.onInput(ctrl.toByteArray(Charsets.UTF_8))
                        return true
                    }
                }
                if (text != null) listener?.onInput(text.toString().toByteArray(Charsets.UTF_8))
                return true
            }
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength) { listener?.onInput(byteArrayOf(0x7f)) }
                return true
            }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength) { listener?.onInput(byteArrayOf(0x7f)) }
                return true
            }
        }
    }

    /** Declared before textPaint because the paint initialiser reads it. */
    var textSizePx = 30f
        set(v) { field = v; textPaint.textSize = v; requestLayout() }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = textSizePx
    }
    private val bgPaint = Paint()
    private val cursorPaint = Paint()

    private var cellW = 0f
    private var cellH = 0f
    private var cols = 0
    private var rows = 0

    // Palette: a readable dark scheme, roughly xterm's defaults.
    private val fgDefault = Color.parseColor("#d0d0d0")
    private val bgDefault = Color.parseColor("#0c0c0c")
    private val ansi16 = intArrayOf(
        0xFF000000.toInt(), 0xFFCC241F.toInt(), 0xFF2BA02B.toInt(), 0xFFD7AF27.toInt(),
        0xFF3A6FD8.toInt(), 0xFF9B4BB8.toInt(), 0xFF2A9D8F.toInt(), 0xFFD0D0D0.toInt(),
        0xFF5A5A5A.toInt(), 0xFFFF5F52.toInt(), 0xFF5BD75B.toInt(), 0xFFE8D05D.toInt(),
        0xFF6A9BFF.toInt(), 0xFFC08BFF.toInt(), 0xFF5FD7C7.toInt(), 0xFFFFFFFF.toInt()
    )

    fun attach(e: TerminalEmulator) {
        emu = e
        recomputeMetrics()
        invalidate()
    }

    /** Grid size implied by the current view geometry; used before the first layout. */
    fun rowsForLayout(): Int = if (cellH > 0) (height / cellH).toInt().coerceAtLeast(6) else 24
    fun colsForLayout(): Int = if (cellW > 0) (width / cellW).toInt().coerceAtLeast(20) else 80

    private fun recomputeMetrics() {
        val fm = textPaint.fontMetrics
        cellW = textPaint.measureText("M")
        cellH = fm.descent - fm.ascent
        cols = if (cellW > 0) (width / cellW).toInt().coerceAtLeast(20) else 80
        rows = if (cellH > 0) (height / cellH).toInt().coerceAtLeast(6) else 24
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeMetrics()
        listener?.onSizeChanged(cols, rows)
    }

    override fun onDraw(canvas: Canvas) {
        val e = emu ?: return
        val bg = Color.parseColor("#0c0c0c")
        canvas.drawColor(bg)

        val emuCols = e.cols
        val emuRows = e.rows

        for (y in 0 until minOf(emuRows, rows)) {
            var x = 0
            while (x < minOf(emuCols, cols)) {
                val c = e.cellAt(y, x)
                // Coalesce the run of identical-style cells, then draw one rect + text.
                var end = x
                while (end + 1 < minOf(emuCols, cols)) {
                    val n = e.cellAt(y, end + 1)
                    if (n.fg != c.fg || n.bg != c.bg || n.attr != c.attr) break
                    end++
                }
                val run = StringBuilder()
                for (i in x..end) run.append(e.cellAt(y, i).ch)
                val text = run.toString()
                val rev = (c.attr and TerminalEmulator.ATTR_REVERSE) != 0

                val bgColor = if (rev) resolveFg(c.fg, fgDefault) else resolveBg(c.bg, bgDefault)
                if (bgColor != bg) {
                    bgPaint.color = bgColor
                    canvas.drawRect(x * cellW, y * cellH, (end + 1) * cellW, (y + 1) * cellH, bgPaint)
                }

                textPaint.color = if (rev) resolveBg(c.bg, bgDefault) else resolveFg(c.fg, fgDefault)
                var style = Typeface.NORMAL
                if ((c.attr and TerminalEmulator.ATTR_BOLD) != 0) style = Typeface.BOLD
                if ((c.attr and TerminalEmulator.ATTR_ITALIC) != 0) style = Typeface.BOLD_ITALIC
                textPaint.typeface = Typeface.create(Typeface.MONOSPACE, style)
                textPaint.textSize = textSizePx

                val fm = textPaint.fontMetrics
                val baseline = y * cellH - fm.ascent
                canvas.drawText(text, x * cellW, baseline, textPaint)

                if ((c.attr and TerminalEmulator.ATTR_UNDERLINE) != 0) {
                    cursorPaint.color = textPaint.color
                    cursorPaint.strokeWidth = 2f
                    canvas.drawLine(x * cellW, y * cellH + fm.descent, (end + 1) * cellW, y * cellH + fm.descent, cursorPaint)
                }
                x = end + 1
            }
        }

        // Cursor: an outline block, so it stays visible over coloured backgrounds.
        if (e.isCursorVisible) {
            val cx = e.cursorCol * cellW
            val cy = e.cursorRow * cellH
            cursorPaint.color = Color.parseColor("#7CFC00")
            cursorPaint.style = Paint.Style.STROKE
            cursorPaint.strokeWidth = 2.5f
            canvas.drawRect(cx, cy, cx + cellW, cy + cellH, cursorPaint)
            cursorPaint.style = Paint.Style.FILL
        }
    }

    private fun resolveFg(v: Int, dflt: Int): Int = when {
        v == 0 -> dflt
        v < 16 -> ansi16[v]
        v < 256 -> xterm256(v - 16)
        else -> {
            val c = v - 24_000_000
            Color.rgb((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
        }
    }

    private fun resolveBg(v: Int, dflt: Int): Int = if (v == 0) dflt else resolveFg(v, dflt)

    /** 6x6x6 cube + 24 greyscale ramp, the standard xterm-256 layout. */
    private fun xterm256(i: Int): Int {
        val levels = intArrayOf(0, 95, 135, 175, 215, 255)
        return when {
            i < 216 -> {
                val r = levels[i / 36]
                val g = levels[(i / 6) % 6]
                val b = levels[i % 6]
                Color.rgb(r, g, b)
            }
            i < 232 -> {
                val v = 8 + (i - 216) * 10
                Color.rgb(v, v, v)
            }
            else -> {
                val v = 18 + (i - 232) * 10
                Color.rgb(v, v, v)
            }
        }
    }

    // ------------------------------------------------------------------ input

    /**
     * View has no onKeyEvent(); onKeyDown is the hook that receives hardware/soft keys.
     * Returning true consumes the key so the IME does not also interpret it.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Special keys first (KeyEncoder), then any printable character carried by the
        // event itself. Without the second step a hardware keyboard - or adb's
        // `input text`, which injects key events rather than IME commits - types
        // nothing at all: letters fall through to super and disappear.
        val s = KeyEncoder.encode(keyCode, event)
            ?: if (event.unicodeChar != 0) String(Character.toChars(event.unicodeChar))
            else return super.onKeyDown(keyCode, event)
        listener?.onInput(s.toByteArray(Charsets.UTF_8))
        return true
    }

    /** Tap = move focus marker; the soft keyboard supplies the rest. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            performClick()
            // Focus on tap, then ask for the keyboard: a terminal with no visible
            // way to type is indistinguishable from a frozen one.
            requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}