package com.opus.piano.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface NavigationIcon {
    data class Vector(val image: ImageVector) : NavigationIcon
    data class Resource(@DrawableRes val res: Int) : NavigationIcon
}

internal data class FloatingNavigationItem(
    val route: String,
    val label: String,
    val outline: NavigationIcon,
    val filled: NavigationIcon,
)

/**
 * Bottom space scrollable screens must reserve so their last content clears the floating pill.
 * It is 0 when the legacy bottom bar is active (Scaffold padding already applies there).
 */
internal val LocalFloatingNavigationClearance = staticCompositionLocalOf { 0.dp }

/** Exact height of the floating bar plus a small visual gap, including the navigation bar inset. */
@Composable
internal fun floatingNavigationClearance(labelsVisible: Boolean): Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val labelHeight = if (labelsVisible) with(density) { 16.sp.toDp() } + 1.dp else 0.dp
    // Outer top 6 + surface top 6 + item box 44 + item vertical padding 4 + label + surface bottom 6
    // + outer bottom 12 + navigation bar inset + 12 gap above the pill.
    return bottomInset + 12.dp + 6.dp + 6.dp + 44.dp + 4.dp + labelHeight + 6.dp + 12.dp + 12.dp
}

@Composable
private fun NavigationIconView(icon: NavigationIcon, tint: Color, modifier: Modifier) {
    when (icon) {
        is NavigationIcon.Vector -> Icon(icon.image, null, modifier, tint = tint)
        is NavigationIcon.Resource -> Icon(painterResource(icon.res), null, modifier, tint = tint)
    }
}

/**
 * Floating bottom navigation: a single solid, fully opaque rounded pill (capsule) containing the
 * five destinations, floating over the page content. The space around and behind the pill is fully
 * transparent and shows the underlying page. No liquid glass, blur, translucency, sheen or glass
 * borders are used. Selected emphasis applies only to the individual item.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FloatingNavigationBar(
    items: List<FloatingNavigationItem>,
    selectedRoute: String,
    labelsVisible: Boolean,
    onSelect: (String) -> Unit,
) {
    val semantics = LocalJournalSemantics.current
    // Outer area is transparent; only the inner pill carries a solid background.
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(NavigationBarDefaults.windowInsets)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = semantics.navigationSurface,
            shape = RoundedCornerShape(percent = 50),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                Modifier.widthIn(max = 640.dp)
                    .selectableGroup()
                    .animateContentSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    FloatingNavigationItemView(
                        item = item,
                        selected = item.route == selectedRoute,
                        labelsVisible = labelsVisible,
                        onSelect = { onSelect(item.route) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.FloatingNavigationItemView(
    item: FloatingNavigationItem,
    selected: Boolean,
    labelsVisible: Boolean,
    onSelect: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "navPressScale",
    )
    val iconSize: Dp by animateDpAsState(
        targetValue = if (selected) 26.dp else 24.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "navIconSize",
    )
    val semantics = LocalJournalSemantics.current
    val activeColor = semantics.action
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) activeColor else inactiveColor,
        animationSpec = tween(220),
        label = "navTint",
    )
    val capsuleColor = semantics.selectedContainer.copy(alpha = 0.78f)
    Column(
        Modifier.weight(1f)
            .focusRequester(requester)
            .onFocusChanged { hasFocus = it.isFocused }
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            )
            .clearAndSetSemantics {
                contentDescription = item.label
                role = Role.Tab
                this.selected = selected
                focused = hasFocus
                requestFocus { requester.requestFocus() }
                onClick { onSelect(); true }
            }
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.matchParentSize()
                    .background(
                        if (selected) capsuleColor else Color.Transparent,
                        RoundedCornerShape(percent = 50),
                    ),
            )
            Crossfade(targetState = selected, animationSpec = tween(220), label = "navIconSwap") { isSelected ->
                Box(
                    Modifier.size(iconSize),
                    contentAlignment = Alignment.Center,
                ) {
                    NavigationIconView(
                        icon = if (isSelected) item.filled else item.outline,
                        tint = tint,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = labelsVisible,
            enter = fadeIn(tween(200)) + expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
            exit = fadeOut(tween(140)) + shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
        ) {
            Text(
                item.label,
                modifier = Modifier.padding(top = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}