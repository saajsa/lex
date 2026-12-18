package com.legumlex.client.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.ui.theme.BorderStrong
import com.legumlex.client.ui.theme.PrimaryText
import com.legumlex.client.ui.theme.Surface1

/** The digits of what was typed or pasted, at most [count] (a pasted "+91 98765..." keeps its last digits when [tail]). */
internal fun digitsOf(s: String, count: Int, tail: Boolean = false): String =
    s.filter { it.isDigit() }.let { if (tail && it.length > count) it.takeLast(count) else it.take(count) }

/**
 * [count] separate digit boxes (a code, a year) over one hidden text input: typing fills the next box, Backspace empties the last
 * one (so it "goes back"), and a paste or the keyboard's SMS suggestion fills every box. The number keypad opens.
 */
@Composable
fun DigitBoxes(value: String, count: Int, onChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value, onValueChange = { onChange(digitsOf(it, count)) }, enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = TextStyle(color = PrimaryText, fontFamily = Inter, fontSize = 18.sp),
        cursorBrush = SolidColor(PrimaryText),
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(count) { i ->
                    val active = focused && i == value.length.coerceAtMost(count - 1)
                    Box(
                        Modifier.size(width = 44.dp, height = 52.dp).background(Surface1, RoundedCornerShape(8.dp))
                            .border(if (active) 2.dp else 1.dp, if (active) PrimaryText else BorderStrong, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(value.getOrNull(i)?.toString().orEmpty(), color = PrimaryText, fontFamily = Inter, fontSize = 18.sp) }
                }
            }
        },
    )
}
