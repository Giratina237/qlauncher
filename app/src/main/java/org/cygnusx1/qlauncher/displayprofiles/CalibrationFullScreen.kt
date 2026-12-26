/*
 * QLauncher - an Android TV launcher.
 * Copyright (C) 2026 QLauncher contributors
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. See the LICENSE file for details.
 */
package org.cygnusx1.qlauncher.displayprofiles

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.cygnusx1.qlauncher.ui.components.onPointerHover
import org.cygnusx1.qlauncher.ui.components.pointerTap
import org.cygnusx1.qlauncher.ui.theme.MaterialIcon
import kotlin.math.abs

/**
 * *Full Screen preview*: pattern [index] over the whole screen. BACK, OK or Menu leave it
 * (Menu also toggles it from the editor, as in Projectivy); LEFT and RIGHT step through the
 * drawable patterns with [onIndexChange].
 */
@Composable
fun CalibrationFullScreen(index: Int, onExit: () -> Unit, onIndexChange: (Int) -> Unit = {}) {
    val focus = remember { FocusRequester() }
    val sdr = remember { CalibrationPatterns.sdr.map { it.index } }
    val curIndex by rememberUpdatedState(index)
    val curOnIndexChange by rememberUpdatedState(onIndexChange)
    val thresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    var controlsHovered by remember { mutableStateOf(false) }

    fun step(delta: Int) {
        if (sdr.isEmpty()) return
        val next = sdr[Math.floorMod(sdr.indexOf(curIndex).coerceAtLeast(0) + delta, sdr.size)]
        curOnIndexChange(next)
    }

    BackHandler(onBack = onExit)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.nativeKeyEvent.action != KeyEvent.ACTION_UP) return@onKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        onExit()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        step(1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        step(-1)
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        CalibrationPattern(
            index = index,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(thresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val startX = down.position.x
                        var fired = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || change.isConsumed) break
                            val dx = change.position.x - startX
                            if (!fired && abs(dx) >= thresholdPx) {
                                fired = true
                                change.consume()
                                step(if (dx < 0f) 1 else -1)
                            }
                        }
                    }
                },
        )
        // Subtle clickable Prev/Next/Close controls for AirRemote.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = if (controlsHovered) 0.65f else 0.3f))
                .onPointerHover { controlsHovered = it }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CalibrationControlButton("chevron_left") { step(-1) }
            CalibrationControlButton("chevron_right") { step(1) }
            CalibrationControlButton("close", onExit)
        }
    }
}

@Composable
private fun CalibrationControlButton(icon: String, onTap: () -> Unit) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (hovered) Color.White.copy(alpha = 0.25f) else Color.Transparent)
            .onPointerHover { hovered = it }
            .pointerTap(onTap = onTap),
        contentAlignment = Alignment.Center,
    ) {
        MaterialIcon(icon, size = 22.dp, tint = Color.White.copy(alpha = if (hovered) 1f else 0.75f))
    }
}
