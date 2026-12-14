package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.EffectRecipe
import com.example.model.SavedAnimation
import com.example.model.SavedLibraryCategory
import com.example.ui.MotionCraftViewModel
import com.example.ui.theme.McBlack
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite

@Composable
fun MyLibraryScreen(
    viewModel: MotionCraftViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val savedAnimations by viewModel.savedAnimations.collectAsStateWithLifecycle()
    val effectRecipes by viewModel.effectRecipes.collectAsStateWithLifecycle()
    val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
    val recentlyImported by viewModel.recentlyImportedAnimation.collectAsStateWithLifecycle()
    val pendingConflict by viewModel.pendingImportConflict.collectAsStateWithLifecycle()

    var activeCategory by remember { mutableStateOf(SavedLibraryCategory.ANIMATIONS) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var showNewSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedAnimation?>(null) }
    var applyPromptTarget by remember { mutableStateOf<SavedAnimation?>(null) }

    BackHandler { onBack() }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            viewModel.importMcAnimFromUri(uri)
        }
    }

    fun launchShareForItems(items: List<SavedAnimation>) {
        if (items.isEmpty()) {
            viewModel.showMessage("Select or save an animation to export.")
            return
        }
        val outFile = viewModel.exportSavedAnimationsToFile(items) ?: return
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, outFile.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export ${outFile.name}"))
        }.onFailure {
            viewModel.showMessage("Saved ${outFile.name} to cache.")
        }
    }

    val filteredAnimations = remember(savedAnimations, activeCategory) {
        if (activeCategory == SavedLibraryCategory.ANIMATIONS) {
            savedAnimations
        } else {
            savedAnimations.filter { it.category == activeCategory }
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
                .padding(horizontal = 16.dp)
        ) {
            // Top bar: Back | "My Library" | Purple "New"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable { onBack() }
                        .testTag("library_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                Text("My Library", style = MaterialTheme.typography.titleLarge, color = McWhite)

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable {
                            if (currentProject == null) {
                                viewModel.showMessage("Open a project and select a layer to save an animation.")
                            } else {
                                showNewSaveDialog = true
                            }
                        }
                        .padding(horizontal = 18.dp)
                        .testTag("library_new_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("New", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // Category Tabs: Animations, Motion, Recipes, Scenes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SavedLibraryCategory.entries.forEach { cat ->
                    val selected = activeCategory == cat
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) McPurpleVibrant else McSurface)
                            .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(11.dp))
                            .clickable { activeCategory = cat }
                            .testTag("library_tab_${cat.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) McWhite else McSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Saved on this phone and available in every project. Tap an item to apply it to the selected layer.",
                style = MaterialTheme.typography.bodySmall,
                color = McSilverMuted
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Main Grid
            Box(modifier = Modifier.weight(1f)) {
                val showRecipesExtras = activeCategory == SavedLibraryCategory.RECIPES && effectRecipes.isNotEmpty()
                if (filteredAnimations.isEmpty() && !showRecipesExtras) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No items in ${activeCategory.label} yet. Tap New to save the selected layer's animation or Import file to load an .mcanim file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = McSilverMuted
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredAnimations, key = { it.id }) { anim ->
                            val isSelected = anim.id in selectedIds
                            LibraryAnimationCard(
                                anim = anim,
                                isSelected = isSelected,
                                onToggleSelect = {
                                    if (isSelected) selectedIds.remove(anim.id) else selectedIds.add(anim.id)
                                },
                                onTapCard = {
                                    if (currentProject == null) {
                                        viewModel.showMessage("Open a project first to apply \"${anim.name}\".")
                                    } else {
                                        applyPromptTarget = anim
                                    }
                                },
                                onRename = { renameTarget = anim },
                                onDuplicate = { viewModel.duplicateSavedAnimation(anim) },
                                onExport = { launchShareForItems(listOf(anim)) },
                                onDelete = {
                                    selectedIds.remove(anim.id)
                                    viewModel.deleteSavedAnimation(anim.id)
                                }
                            )
                        }
                        if (showRecipesExtras) {
                            items(effectRecipes, key = { "recipe_${it.id}" }) { recipe ->
                                RecipeQuickCard(
                                    recipe = recipe,
                                    onApply = {
                                        if (currentProject == null) {
                                            viewModel.showMessage("Open a project first to apply recipe.")
                                        } else {
                                            viewModel.applyEffectRecipe(recipe)
                                            onBack()
                                        }
                                    },
                                    onDelete = { viewModel.deleteEffectRecipe(recipe.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Imported "'Name'" banner with Apply button
            recentlyImported?.let { imported ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(McSurface)
                        .border(1.dp, McPurpleVibrant.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("imported_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Imported \"${imported.name}\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = McWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Ready to use in this project",
                            style = MaterialTheme.typography.labelSmall,
                            color = McSilverMuted
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                                .clickable {
                                    if (currentProject == null) {
                                        viewModel.showMessage("Open a project first to apply.")
                                    } else {
                                        applyPromptTarget = imported
                                    }
                                }
                                .padding(horizontal = 16.dp)
                                .testTag("imported_apply_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Apply", style = MaterialTheme.typography.labelLarge, color = McWhite)
                        }
                        IconButton(
                            onClick = { viewModel.dismissImportedBanner() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, "Dismiss", tint = McSilverMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Bottom bar: Import file | Export selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable {
                            importLauncher.launch(arrayOf("*/*"))
                        }
                        .testTag("library_import_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Import file", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = McWhite)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            val targets = if (selectedIds.isNotEmpty()) {
                                savedAnimations.filter { it.id in selectedIds }
                            } else {
                                filteredAnimations
                            }
                            launchShareForItems(targets)
                        }
                        .testTag("library_export_button"),
                    contentAlignment = Alignment.Center
                ) {
                    val countSuffix = if (selectedIds.isNotEmpty()) " (${selectedIds.size})" else ""
                    Text("Export selected$countSuffix", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = McWhite)
                }
            }
        }
    }

    // Apply Fit vs Keep duration prompt
    applyPromptTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { applyPromptTarget = null },
            containerColor = McSurface,
            title = { Text("Apply \"${target.name}\"", color = McWhite) },
            text = {
                Text(
                    "Choose how keyframe timing maps onto the selected layer.",
                    color = McSilver
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applySavedAnimationToSelectedLayer(target, fitToClip = true)
                        applyPromptTarget = null
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                ) {
                    Text("Fit to clip")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.applySavedAnimationToSelectedLayer(target, fitToClip = false)
                        applyPromptTarget = null
                        onBack()
                    }
                ) {
                    Text("Keep original duration", color = McSilver)
                }
            }
        )
    }

    // Conflict dialog: Keep both vs Replace
    pendingConflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissMcAnimImportConflict() },
            containerColor = McSurface,
            title = { Text("Name already exists", color = McWhite) },
            text = {
                Text(
                    "\"${conflict.conflictingNames.joinToString()}\" is already in My Library. Keep both or replace the existing item?",
                    color = McSilver
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveMcAnimImportConflict(replaceExisting = false) },
                    colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                ) {
                    Text("Keep both")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.resolveMcAnimImportConflict(replaceExisting = true) }
                ) {
                    Text("Replace", color = McPurpleLight)
                }
            }
        )
    }

    // Save New to My Library dialog
    if (showNewSaveDialog) {
        var name by remember { mutableStateOf("My Animation") }
        var category by remember { mutableStateOf(activeCategory) }
        AlertDialog(
            onDismissRequest = { showNewSaveDialog = false },
            containerColor = McSurface,
            title = { Text("Save to My Library", color = McWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = McPurpleVibrant,
                            unfocusedBorderColor = McSurfaceBorder,
                            focusedTextColor = McWhite,
                            unfocusedTextColor = McWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = McSilver)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SavedLibraryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = McPurpleVibrant,
                                    selectedLabelColor = McWhite,
                                    containerColor = McSurfaceElevated,
                                    labelColor = McSilver
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSelectedLayerAnimation(name, categoryOverride = category)
                        showNewSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewSaveDialog = false }) {
                    Text("Cancel", color = McSilver)
                }
            }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            title = "Rename animation",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                viewModel.renameSavedAnimation(target.id, newName)
                renameTarget = null
            }
        )
    }
}

@Composable
private fun LibraryAnimationCard(
    anim: SavedAnimation,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onTapCard: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapCard)
            .testTag("library_card_${anim.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = McSurface),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) McPurpleVibrant else McSurfaceBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Brush.linearGradient(listOf(McPurpleLight, McPurpleVibrant))
                            else Brush.linearGradient(listOf(McPurpleVibrant, McPurpleDeep))
                        )
                        .clickable { onToggleSelect() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(Icons.Default.Check, "Selected", tint = McWhite, modifier = Modifier.size(18.dp))
                    } else {
                        Text("MC", color = McWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.MoreVert, "Options", tint = McSilverMuted, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = McSurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename", color = McWhite) },
                            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, tint = McSilver) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate", color = McWhite) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null, tint = McSilver) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export", color = McWhite) },
                            leadingIcon = { Icon(Icons.Default.IosShare, null, tint = McPurpleLight) },
                            onClick = {
                                menuExpanded = false
                                onExport()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = Color(0xFFEF4444)) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444)) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = anim.name,
                style = MaterialTheme.typography.titleMedium,
                color = McWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = anim.category.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = McSilverMuted,
                    maxLines = 1
                )

                if (anim.isImported) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, McPurpleVibrant.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Imported",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = McPurpleLight
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipeQuickCard(
    recipe: EffectRecipe,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onApply),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = McSurface),
        border = BorderStroke(1.dp, McSurfaceBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(McPurpleVibrant, McPurpleDeep))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("MC", color = McWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, "Options", tint = McSilverMuted, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = McSurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Delete", color = Color(0xFFEF4444)) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444)) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(recipe.name, style = MaterialTheme.typography.titleMedium, color = McWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text("${recipe.effectIds.size} effect(s) • Recipe", style = MaterialTheme.typography.labelSmall, color = McSilverMuted)
        }
    }
}
