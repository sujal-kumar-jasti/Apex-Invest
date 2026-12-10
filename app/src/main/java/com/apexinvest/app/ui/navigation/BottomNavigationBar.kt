package com.apexinvest.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import com.apexinvest.app.ui.util.HyperOsMotion
import kotlin.math.abs

// Data class with badge count support
sealed class BottomNavItem(val route: String, val icon: ImageVector, val label: String, val badgeCount: Int = 0) {
    object Home : BottomNavItem("tab_home", Icons.Default.Home, "Home")
    object Portfolio : BottomNavItem("tab_holdings", Icons.Default.PieChart, "Holdings")
    object Ideas : BottomNavItem("tab_ideas", Icons.Default.Lightbulb, "Ideas")
    object Predict : BottomNavItem("tab_predict", Icons.Default.Analytics, "Predict")
}

private val bottomNavItems = listOf(
    BottomNavItem.Home,
    BottomNavItem.Portfolio,
    BottomNavItem.Ideas,
    BottomNavItem.Predict
)

// ---- Design tokens (tuned to match the HyperOS Phone / Clock bottom bar) ----
private val BarHeight = 68.dp
private val BarInnerPadding = 6.dp
private val BarShape = RoundedCornerShape(percent = 50)       // full pill
private val IndicatorShape = RoundedCornerShape(percent = 50) // full pill

// Spring for the sliding indicator: slightly under-damped so it overshoots a touch (elastic feel).
// Because it is a spring on an Animatable, tapping another tab mid-flight redirects it
// with its current velocity preserved -> interruptible, like HyperOS 4's motion engine.
private const val INDICATOR_DAMPING = 0.72f
private const val INDICATOR_STIFFNESS = 380f

// How much the indicator stretches horizontally while travelling (liquid / elastic effect)
private const val STRETCH_PER_VELOCITY = 0.05f
private const val MAX_STRETCH = 0.28f

@Composable
fun ApexBottomBar(
    navController: NavController,
    modifier: Modifier = Modifier // For BottomCenter alignment
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    // Visibility check for primary tab screens
    val showBottomBar = remember(currentRoute) {
        currentRoute != null && bottomNavItems.any { it.route == currentRoute }
    }

    val isDark = isSystemInDarkTheme()
    val accent = remember(isDark) { if (isDark) Color(0xFF9E86FF) else Color(0xFF673AB7) }
    val containerColor = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val containerAlpha = if (isDark) 0.92f else 0.96f
    val borderColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    val shadowSize = if (isDark) 24.dp else 16.dp

    // Cached hierarchy for active states
    val hierarchyRoutes = remember(currentDestination) {
        currentDestination?.hierarchy?.mapNotNull { it.route }?.toSet() ?: emptySet()
    }
    val selectedIndex = remember(hierarchyRoutes) {
        bottomNavItems.indexOfFirst { hierarchyRoutes.contains(it.route) }.coerceAtLeast(0)
    }

    // Bar slides + fades in/out when moving between tab screens and detail screens
    AnimatedVisibility(
        visible = showBottomBar,
        modifier = modifier,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
            initialOffsetY = { it }
        ) + fadeIn(),
        exit = slideOutVertically(
            animationSpec = spring(dampingRatio = 1f, stiffness = 400f),
            targetOffsetY = { it }
        ) + fadeOut()
    ) {
        val haptics = LocalHapticFeedback.current
        val density = LocalDensity.current

        // Sliding indicator position, in "tab index" units (0f..n-1)
        val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
        LaunchedEffect(selectedIndex) {
            indicatorPos.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = INDICATOR_DAMPING,
                    stiffness = INDICATOR_STIFFNESS
                )
            )
        }

        var barWidthPx by remember { mutableIntStateOf(0) }
        val innerPaddingPx = with(density) { BarInnerPadding.toPx() }
        val itemWidthPx = ((barWidthPx - innerPaddingPx * 2) / bottomNavItems.size).coerceAtLeast(0f)
        val itemWidthDp = with(density) { itemWidthPx.toDp() }

        // Floating container
        Box(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp) // Floating gap
                .fillMaxWidth()
                .height(BarHeight)
                .shadow(shadowSize, BarShape, spotColor = accent.copy(alpha = 0.3f))
                .clip(BarShape)
                .background(containerColor.copy(alpha = containerAlpha))
                .border(1.dp, borderColor, BarShape)
                .onSizeChanged { barWidthPx = it.width }
        ) {
            // 1) Sliding pill indicator (drawn behind the items, one shape that moves)
            if (itemWidthPx > 0f) {
                Box(
                    modifier = Modifier
                        .padding(BarInnerPadding)
                        .width(itemWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = indicatorPos.value * itemWidthPx
                            // Stretch while moving fast, relax when settled
                            val stretch = (abs(indicatorPos.velocity) * STRETCH_PER_VELOCITY)
                                .coerceAtMost(MAX_STRETCH)
                            scaleX = 1f + stretch
                            scaleY = 1f - stretch * 0.25f
                        }
                        .clip(IndicatorShape)
                        .background(accent.copy(alpha = if (isDark) 0.22f else 0.16f))
                )
            }

            // 2) Tab items
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(BarInnerPadding)
            ) {
                bottomNavItems.forEachIndexed { index, item ->
                    BottomBarItem(
                        item = item,
                        selected = index == selectedIndex,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (index != selectedIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    item: BottomNavItem,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // Press-down squish
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = HyperOsMotion.PressSpring,
        label = "bottom_item_press"
    )
    // Selected icon grows slightly and springs
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "bottom_icon_scale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.60f),
        label = "bottom_item_color"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                indication = null, // No default ripple, the sliding pill is the feedback
                interactionSource = interactionSource,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BadgedBox(
                badge = {
                    if (item.badgeCount > 0) {
                        Badge(containerColor = accent, contentColor = Color.White) {
                            Text(item.badgeCount.toString())
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.label,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}
