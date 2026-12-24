package com.opus.piano.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

/** Natural-height content fits normal phones; scrolling remains an accessibility fallback. */
@Composable internal fun JournalViewport(spacing:androidx.compose.ui.unit.Dp=JournalSpace.medium,content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=JournalSpace.page,vertical=JournalSpace.small),
        verticalArrangement=Arrangement.spacedBy(spacing),content=content)
}
@Composable internal fun SettingsRow(title: String, subtitle: String="", action: () -> Unit, trailing: @Composable () -> Unit = {}, leading: (@Composable () -> Unit)? = null) {
    Surface(onClick=action,color=androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            leading?.let { icon ->
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { icon() }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title,style=MaterialTheme.typography.bodyLarge);if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            trailing()
        }
    }
}

/** One button system across all destinations, including dialogs and secondary pages. */
/** Primary actions always use the semantic action accent, never the editorial accent. */
@Composable internal fun JournalPrimaryButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,colors:ButtonColors=defaultActionButtonColors(),contentPadding:PaddingValues=ButtonDefaults.ContentPadding,content:@Composable RowScope.()->Unit) {
    Button(onClick,modifier.heightIn(min=48.dp),enabled,shape=androidx.compose.foundation.shape.RoundedCornerShape(14.dp),colors=colors,contentPadding=contentPadding,content=content)
}
@Composable internal fun defaultActionButtonColors(): ButtonColors {
    val semantic = LocalJournalSemantics.current
    return ButtonDefaults.buttonColors(
        containerColor = semantic.action, contentColor = semantic.onAction,
        disabledContainerColor = semantic.disabledContainer, disabledContentColor = semantic.disabledContent,
    )
}
@Composable internal fun secondaryButtonColors(): ButtonColors {
    val semantic = LocalJournalSemantics.current
    return ButtonDefaults.outlinedButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
        disabledContentColor = semantic.disabledContent,
        disabledContainerColor = semantic.disabledContainer,
    )
}
@Composable internal fun textButtonColors(): ButtonColors {
    val semantic = LocalJournalSemantics.current
    return ButtonDefaults.textButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
        disabledContentColor = semantic.disabledContent,
    )
}
@Composable internal fun journalSliderColors(): SliderColors {
    val semantic = LocalJournalSemantics.current
    return SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        activeTickColor = MaterialTheme.colorScheme.onPrimary,
        inactiveTrackColor = semantic.controlTrack,
        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledThumbColor = semantic.disabledContent,
        disabledActiveTrackColor = semantic.disabledContainer,
        disabledInactiveTrackColor = semantic.disabledContainer,
    )
}
@Composable internal fun JournalSecondaryButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,colors:ButtonColors=secondaryButtonColors(),contentPadding:PaddingValues=ButtonDefaults.ContentPadding,content:@Composable RowScope.()->Unit) {
    OutlinedButton(onClick,modifier.heightIn(min=48.dp),enabled,shape=androidx.compose.foundation.shape.RoundedCornerShape(14.dp),colors=colors,contentPadding=contentPadding,content=content)
}
@Composable internal fun JournalTextButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,colors:ButtonColors=textButtonColors(),contentPadding:PaddingValues=ButtonDefaults.TextButtonContentPadding,content:@Composable RowScope.()->Unit) {
    TextButton(onClick,modifier.heightIn(min=48.dp),enabled,shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),colors=colors,contentPadding=contentPadding,content=content)
}

/**
 * Very subtle five-line staff motif. Decorative only: it never encodes data, so it can sit behind
 * a hero without changing the meaning of anything drawn on top.
 */
@Composable internal fun StaffLines(modifier: Modifier, color: androidx.compose.ui.graphics.Color, alpha: Float = 0.07f) {
    Canvas(modifier) {
        repeat(5) { index ->
            val y = size.height * (index + 1) / 6f
            drawLine(color.copy(alpha = alpha), androidx.compose.ui.geometry.Offset(0f, y),
                androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
    }
}

/**
 * The one dominant card of a screen: more padding, a semantic accent edge and the staff motif.
 * Everything else on the screen should be a plain [JournalCard] or a [JournalSubtleCard].
 */
@Composable internal fun JournalHeroCard(
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = LocalJournalSemantics.current.action,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = journalCardTokens()
    val border = when (tokens.kind) {
        CardStyleKind.ELEVATED -> BorderStroke(1.dp, accent.copy(alpha = .35f))
        CardStyleKind.FLAT -> null
        CardStyleKind.OUTLINED -> tokens.border
    }
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tokens.fill,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = tokens.shadowElevation,
    ) {
        Box {
            StaffLines(Modifier.matchParentSize(), accent)
            Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** Supporting card: a quieter container that follows the selected card style's depth/frame policy. */
@Composable internal fun JournalSubtleCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = journalCardTokens()
    Surface(
        modifier.fillMaxWidth(),
        shape = tokens.shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = tokens.subtleBorder,
        tonalElevation = 0.dp,
        shadowElevation = tokens.subtleShadowElevation,
    ) {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Calm numerals: sans family, tabular figures, no decorative serif inside cards. */
@Composable internal fun JournalNumberText(
    value: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleLarge,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    maxLines: Int = 1,
) {
    Text(value, modifier, style = style.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
        fontFeatureSettings = "tnum", fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
        color = color, maxLines = maxLines, textAlign = textAlign ?: androidx.compose.ui.text.style.TextAlign.Start,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** The reference panel treatment, derived entirely from active theme/card preferences. */
@Composable internal fun JournalCard(modifier:Modifier=Modifier,padding:PaddingValues=PaddingValues(14.dp),verticalSpacing:androidx.compose.ui.unit.Dp?=null,content:@Composable ColumnScope.()->Unit) {
    val tokens = journalCardTokens()
    Surface(
        modifier.fillMaxWidth(),
        shape = tokens.shape,
        color = tokens.fill,
        border = tokens.border,
        tonalElevation = 0.dp,
        shadowElevation = tokens.shadowElevation,
    ) {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(verticalSpacing ?: tokens.verticalSpacing), content = content)
    }
}

/** Card-styled action: same surface, shape, border and elevation as [JournalCard] in the active style. */
@Composable internal fun JournalCardButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = journalCardTokens()
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = tokens.shape,
        color = tokens.fill,
        border = tokens.border,
        tonalElevation = 0.dp,
        shadowElevation = tokens.shadowElevation,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Card-like surface for direct usages that are containers, not controls, dialogs or navigation. */
@Composable internal fun JournalCardSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    style: String = LocalAppearance.current.cards,
    content: @Composable () -> Unit,
) {
    val tokens = journalCardTokens(style)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = tokens.shape,
            color = tokens.fill,
            border = tokens.border,
            tonalElevation = 0.dp,
            shadowElevation = tokens.shadowElevation,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = tokens.shape,
            color = tokens.fill,
            border = tokens.border,
            tonalElevation = 0.dp,
            shadowElevation = tokens.shadowElevation,
            content = content,
        )
    }
}
@Composable internal fun EditorialHeader(title:String,subtitle:String="",back:(()->Unit)?=null,actions:@Composable RowScope.()->Unit={}) {
    Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
        if(back!=null) JournalBackButton(back)
        Column(Modifier.weight(1f)) {Text(title,style=MaterialTheme.typography.headlineMedium);if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        actions()
    }
}
@Composable internal fun JournalBackButton(onClick: () -> Unit, label: String = L.s(R.string.msg_back_b52b)) {
    IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, label) }
}
@Composable internal fun CompactSection(title:String,actionLabel:String?=null,action:()->Unit={}) {
    Row(Modifier.fillMaxWidth().heightIn(min=32.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
        if(actionLabel!=null) JournalTextButton(onClick=action,contentPadding=PaddingValues(horizontal=4.dp,vertical=0.dp)) {Text(actionLabel,style=MaterialTheme.typography.labelMedium);Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp))}
    }
}
