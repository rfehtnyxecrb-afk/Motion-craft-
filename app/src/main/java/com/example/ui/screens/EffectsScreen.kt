package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.EffectDefinition
import com.example.engine.EffectsCatalog
import com.example.model.EffectSection
import com.example.ui.MotionCraftViewModel
import com.example.ui.components.EffectCardPreviewBox
import com.example.ui.theme.McBlack
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McRed
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import kotlinx.coroutines.launch

private enum class EffectsDrawerMode { NONE, FAVORITES, RECENT, RECIPES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectsScreen(
    viewModel: MotionCraftViewModel,
    onBack: () -> Unit,
    onEffectApplied: (EffectDefinition) -> Unit
) {
    val initialSection by viewModel.effectsInitialSection.collectAsStateWithLifecycle()
    val contextBanner by viewModel.effectsContextBanner.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteEffectIds.collectAsStateWithLifecycle()
    val recentIds by viewModel.recentEffectIds.collectAsStateWithLifecycle()
    val recipes by viewModel.effectRecipes.collectAsStateWithLifecycle()

    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember(activeSection) { mutableStateOf<String?>(null) }
    var drawerMode by remember { mutableStateOf(EffectsDrawerMode.NONE) }
    var showSaveRecipeDialog by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    BackHandler {
        if (showSearch) {
            showSearch = false
            searchQuery = ""
        } else {
            onBack()
        }
    }

    val transition = rememberInfiniteTransition(label = "effects_grid_anim")
    val animPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "effects_phase"
    )

    val groups = remember(activeSection) { EffectsCatalog.groupsForSection(activeSection) }
    val sectionColor = Color(activeSection.dotColorHex)

    val filteredBySearch = remember(activeSection, searchQuery, selectedGroup) {
        val base = EffectsCatalog.bySection(activeSection)
        val q = searchQuery.trim().lowercase()
        base.filter { def ->
            val groupMatch = selectedGroup == null || def.group == selectedGroup
            val queryMatch = q.isEmpty() ||
                def.name.lowercase().contains(q) ||
                def.group.lowercase().contains(q) ||
                def.family.lowercase().contains(q) ||
                def.number.contains(q)
            groupMatch && queryMatch
        }
    }

    val groupedEffects = remember(filteredBySearch, groups) {
        groups.mapNotNull { g ->
            val list = filteredBySearch.filter { it.group == g }
            if (list.isEmpty()) null else g to list
        }
    }

    Scaffold(
        containerColor = McBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: Back arrow, "Effects", "Search"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onBack() }
                        .testTag("effects_back_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                Text("Effects", style = MaterialTheme.typography.titleLarge, color = McWhite)

                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showSearch) McPurpleVibrant else McSurface)
                        .border(1.dp, if (showSearch) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("effects_search_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        if (showSearch) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Search effects",
                        tint = McWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Search", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ${activeSection.title} or number (e.g. Raster, 001)", color = McSilverMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = sectionColor,
                        unfocusedBorderColor = McSurfaceBorder,
                        focusedTextColor = McWhite,
                        unfocusedTextColor = McWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // Context Banner (Pages 20, 31, 33)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141122))
                    .border(1.dp, McPurpleVibrant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = contextBanner.targetLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = McWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = contextBanner.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = McSilver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 5 Section Tabs with colored dots (Pages 22, 24, 26, 28, 30)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(McSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EffectSection.entries.forEach { section ->
                    val selected = activeSection == section
                    val tabColor = Color(section.dotColorHex)
                    val selectedTextColor = if (section == EffectSection.THREE_D) McWhite else Color(0xFF0A0A0E)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) tabColor else Color.Transparent)
                            .clickable {
                                activeSection = section
                                selectedGroup = null
                                scope.launch { gridState.scrollToItem(0) }
                            }
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                            .testTag("effect_tab_${section.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!selected) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(tabColor)
                            )
                        } else {
                            Spacer(modifier = Modifier.height(7.dp))
                        }
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) selectedTextColor else McSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Group Chips + Section Total
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${activeSection.title} · 200 effects",
                    style = MaterialTheme.typography.labelLarge,
                    color = sectionColor
                )
                Text(
                    text = "${filteredBySearch.size} shown",
                    style = MaterialTheme.typography.labelSmall,
                    color = McSilverMuted
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GroupFilterChip(
                    label = "All",
                    selected = selectedGroup == null,
                    accent = sectionColor
                ) { selectedGroup = null }

                groups.forEach { groupName ->
                    GroupFilterChip(
                        label = groupName,
                        selected = selectedGroup == groupName,
                        accent = sectionColor
                    ) { selectedGroup = if (selectedGroup == groupName) null else groupName }
                }
            }

            // 3-Column Grid of Effects
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp)
            ) {
                groupedEffects.forEach { (groupName, groupItems) ->
                    item(key = "header_$groupName", span = { GridItemSpan(3) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = groupName,
                                style = MaterialTheme.typography.titleMedium,
                                color = sectionColor
                            )
                            Text(
                                text = "${groupItems.size} effects",
                                style = MaterialTheme.typography.labelMedium,
                                color = McSilverMuted
                            )
                        }
                    }

                    items(groupItems, key = { it.id }) { effect ->
                        val isFav = favoriteIds.contains(effect.id)
                        EffectCatalogCard(
                            effect = effect,
                            sectionColor = sectionColor,
                            isFavorite = isFav,
                            phase = animPhase,
                            onToggleFav = { viewModel.toggleFavoriteEffect(effect.id) },
                            onClick = {
                                viewModel.applyEffectFromLibrary(effect)
                                onEffectApplied(effect)
                            }
                        )
                    }
                }

                item(key = "footer_note", span = { GridItemSpan(3) }) {
                    Text(
                        text = "Any effect works on any layer: text, video, shapes or camera.",
                        style = MaterialTheme.typography.labelSmall,
                        color = McSilverMuted,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            // Bottom Bar: Favorites, Recent, My recipes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .border(1.dp, McSurfaceBorder.copy(alpha = 0.5f), RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EffectsBottomTab(
                    icon = Icons.Default.StarBorder,
                    label = "Favorites",
                    badgeCount = favoriteIds.size
                ) { drawerMode = EffectsDrawerMode.FAVORITES }

                EffectsBottomTab(
                    icon = Icons.Default.History,
                    label = "Recent",
                    badgeCount = recentIds.size
                ) { drawerMode = EffectsDrawerMode.RECENT }

                EffectsBottomTab(
                    icon = Icons.Default.BookmarkBorder,
                    label = "My recipes",
                    badgeCount = recipes.size
                ) { drawerMode = EffectsDrawerMode.RECIPES }
            }
        }
    }

    if (drawerMode != EffectsDrawerMode.NONE) {
        ModalBottomSheet(
            onDismissRequest = { drawerMode = EffectsDrawerMode.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (drawerMode) {
                    EffectsDrawerMode.FAVORITES -> {
                        Text("Favorites (${favoriteIds.size})", style = MaterialTheme.typography.titleLarge, color = McWhite)
                        val favEffects = favoriteIds.mapNotNull { EffectsCatalog.findById(it) }
                        if (favEffects.isEmpty()) {
                            Text("Tap the star on any effect card to save it here.", color = McSilverMuted)
                        } else {
                            LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(favEffects, key = { it.id }) { eff ->
                                    SavedEffectRow(
                                        effect = eff,
                                        isFav = true,
                                        onToggleFav = { viewModel.toggleFavoriteEffect(eff.id) },
                                        onApply = {
                                            drawerMode = EffectsDrawerMode.NONE
                                            viewModel.applyEffectFromLibrary(eff)
                                            onEffectApplied(eff)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    EffectsDrawerMode.RECENT -> {
                        Text("Recent Effects", style = MaterialTheme.typography.titleLarge, color = McWhite)
                        val recEffects = recentIds.mapNotNull { EffectsCatalog.findById(it) }
                        if (recEffects.isEmpty()) {
                            Text("Effects you apply will appear here.", color = McSilverMuted)
                        } else {
                            LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(recEffects, key = { it.id }) { eff ->
                                    SavedEffectRow(
                                        effect = eff,
                                        isFav = favoriteIds.contains(eff.id),
                                        onToggleFav = { viewModel.toggleFavoriteEffect(eff.id) },
                                        onApply = {
                                            drawerMode = EffectsDrawerMode.NONE
                                            viewModel.applyEffectFromLibrary(eff)
                                            onEffectApplied(eff)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    EffectsDrawerMode.RECIPES -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("My recipes", style = MaterialTheme.typography.titleLarge, color = McWhite)
                            Button(
                                onClick = { showSaveRecipeDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                            ) {
                                Text("Save current")
                            }
                        }
                        if (recipes.isEmpty()) {
                            Text("Save active effects from the selected layer as reusable recipes.", color = McSilverMuted)
                        } else {
                            LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(recipes, key = { it.id }) { recipe ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(McSurface)
                                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                                            .clickable {
                                                viewModel.applyEffectRecipe(recipe)
                                                drawerMode = EffectsDrawerMode.NONE
                                                onBack()
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(recipe.name, style = MaterialTheme.typography.titleMedium, color = McWhite)
                                            Text("${recipe.effectIds.size} effects", style = MaterialTheme.typography.labelSmall, color = McPurpleLight)
                                        }
                                        IconButton(onClick = { viewModel.deleteEffectRecipe(recipe.id) }) {
                                            Icon(Icons.Default.DeleteOutline, "Delete recipe", tint = McRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    EffectsDrawerMode.NONE -> Unit
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showSaveRecipeDialog) {
        var recipeName by remember { mutableStateOf("My Effect Stack") }
        AlertDialog(
            onDismissRequest = { showSaveRecipeDialog = false },
            containerColor = McSurface,
            title = { Text("Save Effect Recipe", color = McWhite) },
            text = {
                OutlinedTextField(
                    value = recipeName,
                    onValueChange = { recipeName = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = McPurpleVibrant,
                        unfocusedBorderColor = McSurfaceBorder,
                        focusedTextColor = McWhite,
                        unfocusedTextColor = McWhite
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentTargetEffectsAsRecipe(recipeName)
                        showSaveRecipeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveRecipeDialog = false }) { Text("Cancel", color = McSilver) }
            }
        )
    }
}

@Composable
private fun GroupFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent else McSurface)
            .border(1.dp, if (selected) accent else McSurfaceBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color(0xFF0A0A0E) else McSilver
        )
    }
}

@Composable
private fun EffectCatalogCard(
    effect: EffectDefinition,
    sectionColor: Color,
    isFavorite: Boolean,
    phase: Float,
    onToggleFav: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("effect_card_${effect.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            EffectCardPreviewBox(
                effect = effect,
                phase = phase,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "Favorite",
                tint = if (isFavorite) sectionColor else McSilverMuted.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(16.dp)
                    .clickable(onClick = onToggleFav)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = effect.name,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = McWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = effect.number,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = sectionColor
        )
    }
}

@Composable
private fun SavedEffectRow(
    effect: EffectDefinition,
    isFav: Boolean,
    onToggleFav: () -> Unit,
    onApply: () -> Unit
) {
    val accent = Color(effect.section.dotColorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onApply)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(effect.name, style = MaterialTheme.typography.titleMedium, color = McWhite)
            Text("${effect.section.title} · ${effect.group} · #${effect.number}", style = MaterialTheme.typography.labelSmall, color = accent)
        }
        IconButton(onClick = onToggleFav) {
            Icon(
                if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "Favorite",
                tint = if (isFav) accent else McSilverMuted
            )
        }
    }
}

@Composable
private fun EffectsBottomTab(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, label, tint = McSilver, modifier = Modifier.size(16.dp))
        Text(
            text = if (badgeCount > 0) "$label ($badgeCount)" else label,
            style = MaterialTheme.typography.labelMedium,
            color = McSilver
        )
    }
}
