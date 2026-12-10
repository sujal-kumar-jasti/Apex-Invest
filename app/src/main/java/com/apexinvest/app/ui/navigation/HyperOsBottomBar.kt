package com.apexinvest.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexinvest.app.R
import com.apexinvest.app.ui.util.HyperOsMotion
import kotlin.math.abs

private class PillTab(val route: String, @DrawableRes val icon: Int, val label: String)

// Same drawables as your old XML layout
private val pillTabs = listOf(
    PillTab(TAB_HOME, R.drawable.ic_home, "Home"),
    PillTab(TAB_EXPLORE, R.drawable.ic_explore, "Explore"),
    PillTab(TAB_IDEAS, R.drawable.gemini, "Ideas")
)

private val BarHeight = 66.dp
private val GapToProfile = 12.dp
private val HighlightInset = 4.dp
private val TabIconSize = 24.dp
private val ProfileIconSize = 36.dp
private val IconTextGap = 2.dp
private val BarSidePadding = 20.dp
private val BarBottomPadding = 24.dp
private val BarElevation = 16.dp
private val PillShape = RoundedCornerShape(percent = 50)

// Lower damping = more bounce. Higher stiffness = faster slide.
private const val SLIDE_DAMPING = 0.72f
private const val SLIDE_STIFFNESS = 380f
private const val STRETCH_PER_VELOCITY = 0.05f
private const val MAX_STRETCH = 0.28f

@Composable
fun HyperOsBottomBar(
    currentRoute: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onItemSelected: (String) -> Unit
) {
    // Same colors as your old XML bar
    val purple = if (isDark) Color(0xFFBFABFF) else Color(0xFF512DA8)
    val unselected = if (isDark) Color(0xFFC8CCD5) else Color(0xFF545454)
    val gradient = Brush.verticalGradient(
        if (isDark) listOf(Color(0xFF26252A), Color(0xFF232325))
        else listOf(Color(0xFFF0EEF5), Color(0xFFF5F5F7))
    )
    val borderColor = if (isDark) Color(0x50FFFFFF) else Color(0x1E000000)
    val activePill = if (isDark) Color(0x339E86FF) else Color(0x20673AB7)

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val pillIndex = pillTabs.indexOfFirst { it.route == currentRoute }   // -1 when Profile is selected
    val pillActive = pillIndex >= 0
    val profileActive = currentRoute == TAB_PROFILE

    // Sliding highlight position (0..2). Spring => interruptible and slightly bouncy.
    val slidePos = remember { Animatable(pillIndex.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(pillIndex) {
        if (pillIndex >= 0) {
            slidePos.animateTo(
                pillIndex.toFloat(),
                spring(dampingRatio = SLIDE_DAMPING, stiffness = SLIDE_STIFFNESS)
            )
        }
    }
    val slideAlpha by animateFloatAsState(
        targetValue = if (pillActive) 1f else 0f,
        animationSpec = spring(stiffness = 400f),
        label = "slide_alpha"
    )

    var pillWidthPx by remember { mutableIntStateOf(0) }
    val itemWidthPx = pillWidthPx / pillTabs.size.toFloat()
    val itemWidthDp = with(density) { itemWidthPx.toDp() }

    fun select(route: String) {
        if (route != currentRoute) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onItemSelected(route)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = BarSidePadding)
            .padding(bottom = BarBottomPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ---- Main pill with 3 tabs ----
        Box(
            modifier = Modifier
                .weight(1f)
                .height(BarHeight)
                .shadow(BarElevation, PillShape)
                .clip(PillShape)
                .background(gradient)
                .border(0.8.dp, borderColor, PillShape)
                .onSizeChanged { pillWidthPx = it.width }
        ) {
            // The one moving highlight
            if (itemWidthPx > 0f) {
                Box(
                    modifier = Modifier
                        .width(itemWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = slidePos.value * itemWidthPx
                            alpha = slideAlpha
                            val stretch = (abs(slidePos.velocity) * STRETCH_PER_VELOCITY)
                                .coerceAtMost(MAX_STRETCH)
                            scaleX = 1f + stretch
                            scaleY = 1f - stretch * 0.25f
                        }
                        .padding(HighlightInset)
                        .clip(PillShape)
                        .background(activePill)
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                pillTabs.forEach { tab ->
                    HyperTabButton(
                        iconRes = tab.icon,
                        label = tab.label,
                        iconSize = TabIconSize,
                        selected = tab.route == currentRoute,
                        selectedColor = purple,
                        unselectedColor = unselected,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onClick = { select(tab.route) }
                    )
                }
            }
        }

        Spacer(Modifier.width(GapToProfile))

        // ---- Separate round Profile button ----
        val profileHighlightAlpha by animateFloatAsState(
            targetValue = if (profileActive) 1f else 0f,
            animationSpec = spring(stiffness = 400f),
            label = "profile_alpha"
        )
        Box(
            modifier = Modifier
                .size(BarHeight)
                .shadow(BarElevation, CircleShape)
                .clip(CircleShape)
                .background(gradient)
                .border(0.8.dp, borderColor, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = profileHighlightAlpha }
                    .padding(HighlightInset)
                    .clip(CircleShape)
                    .background(activePill)
            )
            HyperTabButton(
                iconRes = R.drawable.ic_profile,
                label = null,
                iconSize = ProfileIconSize,
                selected = profileActive,
                selectedColor = purple,
                unselectedColor = unselected,
                modifier = Modifier.fillMaxSize(),
                onClick = { select(TAB_PROFILE) }
            )
        }
    }
}

@Composable
private fun HyperTabButton(
    @DrawableRes iconRes: Int,
    label: String?,
    iconSize: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = HyperOsMotion.PressSpring,
        label = "press_scale"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "icon_scale"
    )
    val color by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        label = "tab_color"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                indication = null,
                interactionSource = interaction,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label ?: "Profile",
                tint = color,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            if (label != null) {
                Spacer(Modifier.height(IconTextGap))
                Text(
                    text = label,
                    color = color,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}