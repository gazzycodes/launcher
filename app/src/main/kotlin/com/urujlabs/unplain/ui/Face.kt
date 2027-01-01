package com.urujlabs.unplain.ui

import android.graphics.Canvas
import android.graphics.Typeface
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily

fun faceOf(t: Typeface): FontFamily = FontFamily(t)
/** Draws with the same tools as home does. */
fun DrawScope.onPhone(draw: (Canvas) -> Unit) = drawIntoCanvas { draw(it.nativeCanvas) }
