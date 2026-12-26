/*
 * QLauncher - an Android TV launcher.
 * Copyright (C) 2026 QLauncher contributors
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. See the LICENSE file for details.
 */
package org.cygnusx1.qlauncher.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Tracks pointer hover (Enter/Move/Exit) without stealing focus or consuming pointer events.
 */
@Composable
fun Modifier.onPointerHover(
    enabled: Boolean = true,
    onHover: (Boolean) -> Unit,
): Modifier {
    val currentOnHover by rememberUpdatedState(onHover)
    if (!enabled) return this
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                when (event.type) {
                    PointerEventType.Enter, PointerEventType.Move -> currentOnHover(true)
                    PointerEventType.Exit -> currentOnHover(false)
                }
            }
        }
    }
}

/**
 * Handles single pointer tap without adding a focus target (preserving D-pad focus architecture)
 * and cancels cleanly if a drag exceeds touch slop or a parent consumes the pointer.
 */
@Composable
fun Modifier.pointerTap(
    enabled: Boolean = true,
    onTap: () -> Unit,
): Modifier = pointerTapAndLongPress(enabled = enabled, onTap = onTap, onLongPress = null)

/**
 * Handles pointer tap and optional hold-to-long-press without adding a focus target.
 * Cancels cleanly if pointer moves past touch slop, leaves bounds, or is consumed by a drag-scroll.
 */
@Composable
fun Modifier.pointerTapAndLongPress(
    enabled: Boolean = true,
    longPressMs: Long = LONG_PRESS_MS,
    onPressChange: (Boolean) -> Unit = {},
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
): Modifier {
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    if (!enabled) return this
    return this.pointerInput(longPressMs) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val slop = viewConfiguration.touchSlop
            val startPos = down.position
            val longHandler = currentOnLongPress
            currentOnPressChange(true)
            try {
                if (longHandler == null) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        if (!change.pressed) {
                            if (change.position.x in 0f..size.width.toFloat() &&
                                change.position.y in 0f..size.height.toFloat()
                            ) {
                                change.consume()
                                currentOnTap()
                            }
                            break
                        }
                        if ((change.position - startPos).getDistance() > slop) break
                    }
                } else {
                    var cancelled = false
                    var released: PointerInputChange? = null
                    withTimeoutOrNull(longPressMs) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) {
                                cancelled = true
                                return@withTimeoutOrNull
                            }
                            if (!change.pressed) {
                                released = change
                                return@withTimeoutOrNull
                            }
                            if ((change.position - startPos).getDistance() > slop ||
                                change.position.x !in 0f..size.width.toFloat() ||
                                change.position.y !in 0f..size.height.toFloat()
                            ) {
                                cancelled = true
                                return@withTimeoutOrNull
                            }
                        }
                    }
                    val up = released
                    if (up != null) {
                        if (up.position.x in 0f..size.width.toFloat() &&
                            up.position.y in 0f..size.height.toFloat()
                        ) {
                            up.consume()
                            currentOnTap()
                        }
                    } else if (!cancelled) {
                        currentOnPressChange(false)
                        longHandler()
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
            } finally {
                currentOnPressChange(false)
            }
        }
    }
}
