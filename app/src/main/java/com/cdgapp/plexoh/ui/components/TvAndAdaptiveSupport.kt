package com.cdgapp.plexoh.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cdgapp.plexoh.ui.theme.PlexohColors

/**
 * Unwraps ContextWrapper layers safely to retrieve the host Activity for orientation and system-bar control.
 */
tailrec fun Context.findPlexohActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPlexohActivity()
    else -> null
}

/**
 * Adds Android TV / D-Pad focusability and a high-contrast focus ring without changing touch visuals when unfocused.
 */
@Composable
fun Modifier.plexohTvFocusable(
    shape: Shape = RoundedCornerShape(12.dp),
    focusBorderColor: Color = PlexohColors.ElectricCyan,
    borderWidth: Dp = 2.dp,
    enabled: Boolean = true,
    focusScale: Float = 1.02f
): Modifier {
    if (!enabled) return this
    var isFocused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { state -> isFocused = state.isFocused }
        .focusable()
        .then(
            if (isFocused) {
                Modifier
                    .scale(focusScale)
                    .border(width = borderWidth, color = focusBorderColor, shape = shape)
            } else {
                Modifier
            }
        )
}
