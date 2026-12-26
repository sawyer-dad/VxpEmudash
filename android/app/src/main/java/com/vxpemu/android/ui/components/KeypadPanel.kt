package com.vxpemu.android.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton
import com.vxpemu.android.emulator.NativeBridge

/** Android fallback controls when the core's drawn virtual keypad is disabled. */
class KeypadPanel @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val listener: (Int, Boolean) -> Unit = { id, pressed ->
        if (id >= 1000) NativeBridge.nativeSetKeyboard(id - 1000, pressed)
        else NativeBridge.nativeSetPad(id, pressed)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.rgb(8, 12, 18))
        val grid = GridLayout(context).apply {
            columnCount = 3
            rowCount = 7
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            setPadding(8, 4, 8, 4)
        }
        val keys = listOf(
            Key("L", 8), Key("↑", 4), Key("R", 0),
            Key("‹", 6), Key("OK", 3), Key("›", 7),
            Key("A", -1), Key("↓", 5), Key("H", -1),
            Key("1", 1049), Key("2", 1050), Key("3", 1051),
            Key("4", 1052), Key("5", 1053), Key("6", 1054),
            Key("7", 1055), Key("8", 1056), Key("9", 1057),
            Key("*", 9), Key("0", 1048), Key("#", 1),
        )
        keys.forEach { key ->
            val button = MaterialButton(context).apply {
                text = key.label
                textSize = 14f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(32, 44, 62))
                cornerRadius = 10
                insetTop = 0
                insetBottom = 0
                minHeight = dp(42)
                minWidth = 0
                isEnabled = key.id >= 0
                contentDescription = when (key.label) {
                    "L" -> "Left soft key"
                    "R" -> "Right soft key"
                    "OK" -> "OK"
                    "↑" -> "Up"
                    "↓" -> "Down"
                    "‹" -> "Left"
                    "›" -> "Right"
                    else -> key.label
                }
                setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            view.isPressed = true
                            if (key.id >= 0) listener(key.id, true)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            view.isPressed = false
                            if (key.id >= 0) listener(key.id, false)
                            true
                        }
                        else -> false
                    }
                }
            }
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(3, 3, 3, 3)
            }
            grid.addView(button, params)
        }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private data class Key(val label: String, val id: Int)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
