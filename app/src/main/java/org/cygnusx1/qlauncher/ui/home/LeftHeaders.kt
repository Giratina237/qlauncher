/*
 * QLauncher - an Android TV launcher.
 * Copyright (C) 2026 QLauncher contributors
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. See the LICENSE file for details.
 */
package org.cygnusx1.qlauncher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import org.cygnusx1.qlauncher.settings.Keys
import org.cygnusx1.qlauncher.settings.Settings
import org.cygnusx1.qlauncher.ui.components.onPointerHover
import org.cygnusx1.qlauncher.ui.components.pointerTap
import org.cygnusx1.qlauncher.ui.components.pointerTapAndLongPress
import org.cygnusx1.qlauncher.ui.theme.MaterialIcon
import org.cygnusx1.qlauncher.ui.theme.QTheme
import kotlin.math.abs

/**
 * The left headers rail: closed it is a 56 px strip; open,
 * each category is an icon (and title), the focused one with its reorder and settings buttons to
 * its left. UP/DOWN move between categories and scroll the rows with them.
 */
@Composable
fun BoxScope.LeftHeaders(
    rows: List<HomeRow>,
    focus: HomeFocus,
    settings: Settings,
    open: Boolean,
    interactive: Boolean,
    focusedGridCenter: Float,
    alpha: Float,
    onOpenRail: () -> Unit = {},
    onCloseRail: () -> Unit = {},
    onSelectRow: (Int) -> Unit = {},
    onEditCategory: (Int) -> Unit = {},
    onCategoryContent: (Int) -> Unit = {},
    onStartReorder: (Int) -> Unit = {},
    onMoveCategory: (Int, Int) -> Unit = { _, _ -> },
    onFinishReorder: () -> Unit = {},
) {
    val showIcon = settings[Keys.LeftHeaders.showIcon]
    val showTitle = settings[Keys.LeftHeaders.showTitle]
    val showReorder = settings[Keys.LeftHeaders.showReorder]
    val showSettings = settings[Keys.LeftHeaders.showSettings]
    val inHeaders = focus.region == Region.Headers
    val accent = QTheme.colors.accent
    val railWidth = rp(if (showTitle) 420f else 224f)

    // Slim left-edge hover/click handle to open the rail with AirRemote when closed.
    if (!open && interactive) {
        var edgeHovered by remember { mutableStateOf(false) }
        val handleAlpha by animateFloatAsState(if (edgeHovered) 1f else 0f, tween(180), label = "edgeHandle")
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(24.dp)
                .fillMaxHeight()
                .onPointerHover { edgeHovered = it }
                .pointerTap(onTap = onOpenRail),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .graphicsLayer { this.alpha = handleAlpha * alpha }
                    .size(22.dp, 56.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                MaterialIcon("chevron_right", size = 18.dp, tint = Color.White.copy(alpha = 0.9f))
            }
        }
    }

    // Tap outside the open rail to close it (or finish category reorder).
    if (open && interactive) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = railWidth)
                .pointerTap {
                    if (focus.reorderCategory) onFinishReorder() else onCloseRail()
                },
        )
    }

    val pitch = 82f
    val pitchPx = with(LocalDensity.current) { rp(pitch).toPx() }
    val currentMovingId by rememberUpdatedState(focus.reorderCategoryId ?: rows.getOrNull(focus.row)?.id)
    val currentOnMoveCategory by rememberUpdatedState(onMoveCategory)

    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(if (interactive) 250 else 0)) + slideInHorizontally(tween(if (interactive) 250 else 0)) { -it / 4 },
        exit = fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 4 },
        modifier = Modifier.graphicsLayer { this.alpha = alpha },
    ) {
        Box(
            Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                .pointerInput(interactive, focus.reorderCategory, pitchPx) {
                    if (!interactive || !focus.reorderCategory) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val slop = viewConfiguration.touchSlop
                        val startY = down.position.y
                        var lastY = startY
                        var dragging = false
                        var accum = 0f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || change.isConsumed) break
                            if (!dragging) {
                                if (abs(change.position.y - startY) > slop) {
                                    dragging = true
                                    accum = change.position.y - startY
                                    change.consume()
                                }
                            } else {
                                accum += change.position.y - lastY
                                change.consume()
                            }
                            if (dragging && abs(accum) >= pitchPx) {
                                val dir = if (accum > 0f) 1 else -1
                                currentMovingId?.let { currentOnMoveCategory(it, dir) }
                                accum -= dir * pitchPx
                            }
                            lastY = change.position.y
                        }
                    }
                }
                .testTag("left_headers"),
        ) {
            val focusedTop = focusedGridCenter - 33f - 28f
            rows.forEachIndexed { i, row ->
                val y = focusedTop + (i - focus.row) * pitch
                if (y < -100f || y > 1180f) return@forEachIndexed
                val isFocused = i == focus.row
                val isHovered = interactive && focus.hoveredHeaderRow == i
                val dim by animateFloatAsState(if (isFocused || isHovered) 1f else 0.6f, tween(200), label = "headerDim")
                Row(
                    Modifier
                        .offset(x = rp(20f), y = rp(y))
                        .graphicsLayer { this.alpha = dim }
                        .onPointerHover(enabled = interactive) { h ->
                            if (h) focus.hoveredHeaderRow = i else if (focus.hoveredHeaderRow == i) focus.hoveredHeaderRow = null
                        }
                        .testTag("header_" + row.id),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (focus.reorderCategory && isFocused) {
                        HeaderButton(
                            icon = "arrow_upward",
                            visible = true,
                            selected = false,
                            accent = accent,
                            enabled = interactive && i > 0,
                            onTap = { onMoveCategory(row.id, -1) },
                        )
                        Spacer(Modifier.width(rp(5f)))
                        HeaderButton(
                            icon = "arrow_downward",
                            visible = true,
                            selected = false,
                            accent = accent,
                            enabled = interactive && i < rows.lastIndex,
                            onTap = { onMoveCategory(row.id, 1) },
                        )
                        Spacer(Modifier.width(rp(5f)))
                        HeaderButton(
                            icon = "check",
                            visible = true,
                            selected = true,
                            accent = accent,
                            enabled = interactive,
                            onTap = onFinishReorder,
                        )
                        Spacer(Modifier.width(rp(5f)))
                    } else {
                        val buttonsVisible = (isFocused && inHeaders) || isHovered
                        val reorderShown = showReorder && buttonsVisible && !focus.reorderCategory
                        val settingsShown = showSettings && buttonsVisible && !focus.reorderCategory
                        HeaderButton(
                            icon = "swap_vert",
                            visible = reorderShown,
                            selected = isFocused && focus.headerAction == 2 && inHeaders,
                            accent = accent,
                            enabled = interactive && reorderShown,
                            onTap = { onStartReorder(row.id) },
                        )
                        Spacer(Modifier.width(rp(5f)))
                        HeaderButton(
                            icon = "settings",
                            visible = settingsShown,
                            selected = isFocused && focus.headerAction == 1 && settingsShown && inHeaders,
                            accent = accent,
                            enabled = interactive && settingsShown,
                            onTap = { onEditCategory(row.id) },
                            onLongPress = { onCategoryContent(row.id) },
                        )
                        Spacer(Modifier.width(rp(5f)))
                    }
                    Row(
                        Modifier
                            .pointerTap(enabled = interactive && !focus.reorderCategory) { onSelectRow(i) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(rp(57f))
                                .background(
                                    if ((isFocused && inHeaders && focus.headerAction == 0) || isHovered) {
                                        Color.Black.copy(alpha = 0.45f)
                                    } else {
                                        Color.Transparent
                                    },
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showIcon) CategoryIcon(row, rp(48f), if (isFocused || isHovered) accent else Color.White)
                        }
                        if (showTitle) {
                            Spacer(Modifier.width(rp(16f)))
                            Text(
                                row.title,
                                color = Color.White,
                                style = QTheme.type.headerLabel.copy(fontFeatureSettings = "smcp"),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(
    icon: String,
    visible: Boolean,
    selected: Boolean,
    accent: Color,
    enabled: Boolean = false,
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    var hovered by remember { mutableStateOf(false) }
    val active = selected || (enabled && hovered)
    val a by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "headerButton")
    val shift by animateFloatAsState(if (visible) 0f else 20f, tween(200), label = "headerButtonShift")
    Box(
        Modifier
            .size(rp(48f))
            .graphicsLayer {
                alpha = a
                translationX = shift
            }
            .background(if (active) Color.Black.copy(alpha = 0.55f) else Color.Transparent, CircleShape)
            .onPointerHover(enabled = enabled) { hovered = it }
            .then(
                if (enabled && onTap != null) {
                    Modifier.pointerTapAndLongPress(onTap = onTap, onLongPress = onLongPress)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        MaterialIcon(
            icon,
            size = rp(36f),
            tint = when {
                !enabled && visible && onTap != null -> Color.White.copy(alpha = 0.3f)
                active -> accent
                else -> Color.White.copy(alpha = 0.8f)
            },
        )
    }
}
