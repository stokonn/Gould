package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.activity.domain.ActivityCosmetic
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.activity.domain.CosmeticCategory
import com.opus.piano.activity.domain.CosmeticRarity
import com.opus.piano.data.*
import com.opus.piano.i18n.L

@Composable internal fun CosmeticCollectionScreen(model: ActivityViewModel, back: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxHeight().widthIn(max = 720.dp).fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                JournalBackButton(back, L.s(R.string.activity_cancel))
                Text(L.s(R.string.activity_collection), style = MaterialTheme.typography.headlineMedium)
            }
            CosmeticCollectionContent(model, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Shared collection body reused by the standalone Activity route and the Appearance tab. */
@Composable internal fun CosmeticCollectionContent(model: ActivityViewModel, modifier: Modifier = Modifier) {
    val state by model.state.collectAsStateWithLifecycle()
    val ownedIds = state.owned.map { it.cosmeticId }.toSet()
    val activeIds = state.loadout.map { it.cosmeticId }.toSet()
    var selectedId by remember(state.owned, state.loadout) {
        mutableStateOf(activeIds.firstOrNull { it in ownedIds } ?: state.owned.firstOrNull()?.cosmeticId)
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(L.s(R.string.activity_collection_unlock_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CosmeticCollection(state.owned, state.loadout, selectedId, onSelect = { selectedId = it }, onApply = { cosmetic -> model.equip(cosmetic.category.name, cosmetic.id) })
    }
}

@Composable private fun CosmeticCollection(
    owned: List<CosmeticOwnership>,
    loadout: List<CosmeticLoadout>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onApply: (ActivityCosmetic) -> Unit,
) {
    val ownedIds = owned.mapTo(mutableSetOf()) { it.cosmeticId }
    val equipped = loadout.associate { it.category to it.cosmeticId }
    ActivityCosmetics.all.forEach { cosmetic ->
        val isOwned = cosmetic.id in ownedIds
        val active = equipped[cosmetic.category.name] == cosmetic.id
        val selected = selectedId == cosmetic.id
        Surface(shape = MaterialTheme.shapes.medium,
            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .3f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))) {
            Column(Modifier.fillMaxWidth().then(if (isOwned) Modifier.clickable(role = Role.Button) { onSelect(cosmetic.id) } else Modifier).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CosmeticPreview(cosmetic, Modifier.size(52.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(cosmeticName(cosmetic), style = MaterialTheme.typography.titleSmall)
                        Text(rarityLabel(cosmetic.rarity), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(L.s(if (isOwned) R.string.activity_owned else R.string.activity_locked), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!isOwned) Text(L.s(R.string.activity_cosmetic_unlock_requirement), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (selected) Text(L.s(R.string.activity_cosmetic_selected), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        if (active) Text(L.s(R.string.activity_equipped), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (isOwned && selected && !active) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        JournalPrimaryButton(onClick = { onApply(cosmetic) }) {
                            Icon(Icons.Outlined.Check, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.s(R.string.activity_apply_cosmetic))
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun CosmeticPreview(cosmetic: ActivityCosmetic, modifier: Modifier = Modifier) {
    val color = Color(cosmetic.color.toInt())
    Box(modifier.clip(if (cosmetic.category == CosmeticCategory.AVATAR) CircleShape else RoundedCornerShape(14.dp)).background(color.copy(alpha = .22f)), contentAlignment = Alignment.Center) {
        Text(when (cosmetic.category) {
            CosmeticCategory.AVATAR -> "♫"
            CosmeticCategory.FRAME -> "◉"
            CosmeticCategory.BACKGROUND -> "▧"
            CosmeticCategory.HEATMAP -> "▦"
            CosmeticCategory.GRAPH -> "⌁"
        }, color = color, style = MaterialTheme.typography.headlineMedium)
    }
}

internal fun cosmeticName(cosmetic: ActivityCosmetic) = if (L.locale.language == "cs") cosmetic.nameCs else cosmetic.nameEn
internal fun rarityLabel(rarity: CosmeticRarity) = L.s(when (rarity) {
    CosmeticRarity.COMMON -> R.string.activity_rarity_common
    CosmeticRarity.RARE -> R.string.activity_rarity_rare
    CosmeticRarity.EPIC -> R.string.activity_rarity_epic
    CosmeticRarity.LEGENDARY -> R.string.activity_rarity_legendary
})
