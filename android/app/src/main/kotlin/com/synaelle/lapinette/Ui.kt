// SPDX-License-Identifier: GPL-3.0-or-later

// Both looks in plain platform views, dark only. Pocket is very dark plum with pink, Lookout near
// black with a soft yellow.

package com.synaelle.lapinette

import android.app.Activity
import android.content.Context
import android.content.res.AssetManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.synaelle.lapinette.lib.Look

/** The colours of what sits on one surface. Pocket's due card has its own, dark on pink. */
class Tone(
    val text: Int,
    val muted: Int,
    val field: Int,
    val hint: Int,
    val button: Int,
    val main: Int,
    val onMain: Int,
    val error: Int,
    val focus: Int,
)

class Palette(
    val ground: Int,
    val card: Int,
    val rule: Int,
    val box: Int,
    val accent: Int,
    val onAccent: Int,
    /** The add fields, a step above the ground with a soft edge, so it is plain where to type. */
    val entry: Int,
    val entryEdge: Int,
    val entryHint: Int,
    val selection: Int,
    val plain: Tone,
    val due: Tone,
) {
    companion object {
        private fun c(rgb: Int) = rgb or 0xFF000000.toInt()

        private val pocket = Palette(
            ground = c(0x1B0F13), card = c(0x2D1C22), rule = c(0x38252C), box = c(0x997481),
            accent = c(0xFD9DB5), onAccent = c(0x30101E),
            entry = c(0x2F1C23), entryEdge = c(0x724F5C), entryHint = c(0xBDADB2), selection = c(0x743647),
            plain = Tone(
                text = c(0xF9ECF0), muted = c(0xBBA3AB), field = c(0x10070A), hint = c(0xBBA3AB),
                button = c(0x412A32), main = c(0xFD9DB5), onMain = c(0x30101E), error = c(0xFEAF83),
                focus = c(0xFD9DB5),
            ),
            due = Tone(
                text = c(0x30101E), muted = c(0x552639), field = c(0xFFC0CE), hint = c(0x552639),
                button = c(0xE8859F), main = c(0x30101E), onMain = c(0xFFC0CE), error = c(0x30101E),
                focus = c(0x30101E),
            ),
        )
        private val lookoutTone = Tone(
            text = c(0xE6DFD8), muted = c(0xA39A92), field = c(0x0E0D0D), hint = c(0xA39A92),
            button = c(0x2B2725), main = c(0xF0CF8E), onMain = c(0x231A0A), error = c(0xF0A58E),
            focus = c(0xF0CF8E),
        )
        private val lookout = Palette(
            ground = c(0x0E0D0D), card = c(0x1A1817), rule = c(0x2B2725), box = c(0x7A716A),
            accent = c(0xF0CF8E), onAccent = c(0x231A0A),
            entry = c(0x1F1C1B), entryEdge = c(0x5C544E), entryHint = c(0xAEA8A3), selection = c(0x4D4126),
            plain = lookoutTone,
            due = lookoutTone,
        )

        fun of(look: Look) = if (look == Look.LOOKOUT) lookout else pocket
    }
}

/** M PLUS Rounded 1c in the two weights used, without its Japanese. */
object Type {
    lateinit var medium: Typeface
        private set
    lateinit var bold: Typeface
        private set

    fun load(assets: AssetManager) {
        if (::medium.isInitialized) return
        medium = Typeface.createFromAsset(assets, "fonts/MPLUSRounded1c-500.ttf")
        bold = Typeface.createFromAsset(assets, "fonts/MPLUSRounded1c-800.ttf")
    }
}

const val RADIUS = 10
const val CARD_RADIUS = 14

/** The height of what is touched or typed in. */
const val CONTROL = 48

/** One builder of views per screen, holding its palette. */
class Ui(val context: Context, val look: Look) {
    val palette = Palette.of(look)

    init {
        Type.load(context.assets)
    }

    fun dp(value: Number): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()

    /** The room for text of this many dp at its usual size, when text is made larger on the phone. */
    fun textRoom(dp: Int): Int = (dp * context.resources.configuration.fontScale).toInt()

    /** What is left of the screen's width, in dp, beside this much. */
    fun roomBeside(dp: Int): Int = context.resources.configuration.screenWidthDp - dp

    fun box(fill: Int, stroke: Int? = null, radius: Number = RADIUS, width: Number = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(width), stroke)
        }

    /** A pressable background: the fill, a ripple when pressed, a ring on keyboard focus. */
    fun pressable(fill: Int, tone: Tone = palette.plain, radius: Number = RADIUS): Drawable {
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), box(fill, tone.focus, radius, 2))
            addState(intArrayOf(), box(fill, null, radius))
        }
        val ripple = ColorStateList.valueOf(tone.text and 0x00FFFFFF or 0x22000000)
        return RippleDrawable(ripple, states, box(0xFFFFFFFF.toInt(), null, radius))
    }

    fun text(
        value: CharSequence = "",
        size: Number = 16,
        color: Int = palette.plain.text,
        face: Typeface = Type.medium,
    ): TextView = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size.toFloat())
        setTextColor(color)
        typeface = face
        includeFontPadding = false
    }

    fun iconButton(resource: Int, label: String, color: Int = palette.plain.muted, onClick: () -> Unit): ImageButton =
        ImageButton(context).apply {
            setImageResource(resource)
            imageTintList = ColorStateList.valueOf(color)
            contentDescription = label
            tooltipText = label
            background = pressable(0)
            setOnClickListener { onClick() }
        }

    /** A button of words. Without a fill it is for what is used less. */
    fun button(label: String, tone: Tone = palette.plain, filled: Boolean = true, onClick: () -> Unit): Button =
        Button(context).apply {
            text = label
            isSingleLine = true
            isAllCaps = false
            stateListAnimator = null
            typeface = if (filled) Type.bold else Type.medium
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(if (filled) tone.text else tone.muted)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = dp(CONTROL)
            setPadding(dp(if (filled) 16 else 12), 0, dp(if (filled) 16 else 12), 0)
            background = pressable(if (filled) tone.button else 0, tone)
            setOnClickListener { onClick() }
        }

    /** Marks the button as the one to press now, or greys it out when there is nothing to do yet. */
    fun emphasize(button: Button, tone: Tone, main: Boolean, ready: Boolean = true) {
        if (button.tag == main to ready) return
        button.tag = main to ready
        button.background = pressable(if (main) tone.main else tone.button, tone)
        button.setTextColor(if (main) tone.onMain else if (ready) tone.text else tone.muted)
    }

    fun fieldBackground(tone: Tone, entry: Boolean): Drawable {
        val fill = if (entry) palette.entry else tone.field
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), box(fill, tone.focus, RADIUS, 2))
            addState(intArrayOf(), box(fill, if (entry) palette.entryEdge else null))
        }
    }

    fun field(hint: String, tone: Tone = palette.plain, entry: Boolean = false): EditText = EditText(context).apply {
        this.hint = hint
        setHintTextColor(if (entry) palette.entryHint else tone.hint)
        setTextColor(tone.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Type.medium
        includeFontPadding = false
        highlightColor = palette.selection
        background = fieldBackground(tone, entry)
        setPadding(dp(12), 0, dp(12), 0)
        gravity = Gravity.CENTER_VERTICAL
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setSingleLine()
        // after the single line, which sets a height of its own
        minHeight = dp(CONTROL)
        // a field's cursor colour can be set from Android 10
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textCursorDrawable = GradientDrawable().apply {
                setColor(tone.focus)
                setSize(dp(2), dp(20))
            }
        }
    }

    fun row(vararg children: View): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        children.forEach(::addView)
    }

    fun column(vararg children: View): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        children.forEach(::addView)
    }

    fun ellipsize(view: TextView, lines: Int): TextView = view.apply {
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
    }
}

/** The window in the chosen look, with light icons in the status bar. */
fun Activity.applyLook(look: Look): Ui {
    setTheme(if (look == Look.LOOKOUT) R.style.Lapinette_Lookout else R.style.Lapinette_Pocket)
    val ui = Ui(this, look)
    window.decorView.setBackgroundColor(ui.palette.ground)
    return ui
}

/** Keeps the content clear of the status bar, the navigation bar and the keyboard. */
fun View.padForBars() {
    // holds the focus while no field has it, without lighting up for a hardware keyboard
    isFocusableInTouchMode = true
    defaultFocusHighlightEnabled = false
    setOnApplyWindowInsetsListener { view, insets ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        } else {
            @Suppress("DEPRECATION")
            view.setPadding(
                insets.systemWindowInsetLeft,
                insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,
                insets.systemWindowInsetBottom,
            )
        }
        insets
    }
}

/** Marks a title for screen readers, which can jump from one to the next (Android 9 and later). */
fun View.heading() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
}

fun LinearLayout.LayoutParams.margins(ui: Ui, start: Number = 0, top: Number = 0, end: Number = 0, bottom: Number = 0) =
    apply {
        setMargins(0, ui.dp(top), 0, ui.dp(bottom))
        marginStart = ui.dp(start)
        marginEnd = ui.dp(end)
    }

fun wide(height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)

fun weighted() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

fun wrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

fun View.showIf(shown: Boolean) {
    visibility = if (shown) View.VISIBLE else View.GONE
}

/** Shows a line of text, or takes it away when there is none. */
fun TextView.say(line: String?) {
    text = line ?: ""
    showIf(line != null)
}

fun EditText.onText(change: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) = change(s.toString())
})

/** Enter in a single-line field runs the form's main action, or goes to the next field. */
fun EditText.onEnter(key: Int = EditorInfo.IME_ACTION_DONE, action: () -> Unit) {
    imeOptions = key
    setOnEditorActionListener { _, id, event ->
        // the keyboard's own key comes without an event, a hardware Enter with its press
        if (if (event == null) id == key else event.repeatCount == 0) action()
        event != null || id == key
    }
    // the release can reach the field focused since, which would take it as an Enter and move on
    setOnKeyListener { _, code, event -> code == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP }
}

fun EditText.write(text: String) {
    setText(text)
    setSelection(length())
}

fun EditText.showKeyboard() {
    requestFocus()
    context.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0)
}

fun View.hideKeyboard() {
    context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    clearFocus()
}
