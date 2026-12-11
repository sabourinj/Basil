package com.basil.grocyscanner.bazel.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.data.local.DatabaseBackendMode
import com.basil.grocyscanner.bazel.domain.model.ExpirationHelper
import com.basil.grocyscanner.bazel.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.LocationZone
import com.basil.grocyscanner.bazel.ui.BazelUiState
import com.basil.grocyscanner.bazel.ui.theme.BasilGreenDarkText
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen

@Composable
fun InventoryScreen(
    uiState: BazelUiState,
    onSelectLocation: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleLowStockOnly: () -> Unit,
    onToggleShowOutOfStock: () -> Unit,
    onAdjustQuantity: (String, Int) -> Unit,
    onEditItem: (InventoryItem) -> Unit,
    onOpenScanner: () -> Unit,
    onAddManualItem: (String?) -> Unit,
    onRefreshBackend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                BasilHeaderSection(
                    uiState = uiState,
                    onSelectLocation = onSelectLocation,
                    onRefreshBackend = onRefreshBackend,
                )
            }

            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search groceries, batteries, or barcode...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inventory_search_input"),
                    )

                    // Category / Grocy product group & low-stock chips
                    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
                    val availableCategories: List<InventoryCategoryOption> = uiState.categories
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = uiState.showLowStockOnly,
                            onClick = onToggleLowStockOnly,
                            label = {
                                Text("Low Stock (${uiState.lowStockItems.size})")
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("filter_low_stock_chip"),
                        )

                        FilterChip(
                            selected = uiState.selectedCategoryId == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text(if (isGrocy) "All Groups" else "All Categories") },
                        )

                        availableCategories.forEach { category ->
                            val selected = uiState.selectedCategoryId == category.id
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onSelectCategory(if (selected) null else category.id)
                                },
                                label = {
                                    Text(
                                        if (isGrocy && category.itemCount > 0) {
                                            "${category.name} (${category.itemCount})"
                                        } else {
                                            category.name
                                        },
                                    )
                                },
                                modifier = Modifier.testTag("filter_category_chip_${category.id}"),
                            )
                        }
                    }

                    // Subtle in-stock vs show-all toggle row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (uiState.showOutOfStock) {
                                "Showing all ${uiState.allItems.size} items"
                            } else if (uiState.outOfStockCount > 0) {
                                "In stock only (${uiState.outOfStockCount} out of stock hidden)"
                            } else {
                                "In stock only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(
                            onClick = onToggleShowOutOfStock,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("inventory_show_all_toggle"),
                        ) {
                            Text(
                                text = if (uiState.showOutOfStock) "In stock only" else "Show all",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            if (uiState.syncError != null) {
                item(key = "sync_error") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = uiState.syncError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            OutlinedButton(
                                onClick = onRefreshBackend,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("inventory_retry_sync_button"),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Sync")
                            }
                        }
                    }
                }
            } else if (uiState.isLoadingInventory && uiState.allItems.isEmpty()) {
                item(key = "loading_inventory") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            } else if (uiState.filteredItems.isEmpty()) {
                item(key = "empty_state") {
                    InventoryEmptyCard(
                        hasAnyItems = uiState.allItems.isNotEmpty(),
                        showingOutOfStock = uiState.showOutOfStock,
                        outOfStockCount = uiState.outOfStockCount,
                        selectedLocationId = uiState.selectedLocationId,
                        onShowAll = onToggleShowOutOfStock,
                        onOpenScanner = onOpenScanner,
                        onAddManualItem = onAddManualItem,
                    )
                }
            } else {
                items(
                    items = uiState.filteredItems,
                    key = { it.id },
                ) { item ->
                    InventoryItemCard(
                        item = item,
                        isGrocyMode = uiState.settings.backendMode == DatabaseBackendMode.GROCY,
                        expiringSoonDays = uiState.settings.expiringSoonDays,
                        onIncrement = { onAdjustQuantity(item.id, 1) },
                        onDecrement = { onAdjustQuantity(item.id, -1) },
                        onClick = { onEditItem(item) },
                    )
                }
                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
    }
}

@Composable
private fun BasilHeaderSection(
    uiState: BazelUiState,
    onSelectLocation: (String?) -> Unit,
    onRefreshBackend: () -> Unit,
) {
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Brand & summary banner using Basil's DarkerHeaderPurple -> DeepPurple gradient
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(DarkerHeaderPurple, DeepPurple),
                        ),
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bazel",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                    )
                    Text(
                        text = if (isGrocy) {
                            "Synced with Grocy server"
                        } else {
                            "House groceries & workshop batteries"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isGrocy) {
                        IconButton(
                            onClick = onRefreshBackend,
                            enabled = !uiState.isRefreshingBackend,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("inventory_grocy_refresh_button"),
                        ) {
                            if (uiState.isRefreshingBackend) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh from Grocy",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    val totalLow = uiState.lowStockItems.size
                    Surface(
                        color = if (totalLow > 0) ErrorRed else SuccessGreen,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = when {
                                totalLow > 0 -> "$totalLow low"
                                uiState.showOutOfStock -> "${uiState.visibleScopeCount} tracked"
                                else -> "${uiState.visibleScopeCount} in stock"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (totalLow > 0) DarkerHeaderPurple else BasilGreenDarkText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // Dynamic location switcher cards (All + Firestore zones or all Grocy locations)
        val locations = uiState.locations
        if (locations.size <= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZoneSummaryCard(
                    title = "All",
                    count = uiState.visibleScopeCount,
                    lowCount = uiState.lowStockItems.size,
                    selected = uiState.selectedLocationId == null,
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.Inventory2,
                    onClick = { onSelectLocation(null) },
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("zone_tab_all"),
                )
                locations.forEach { loc ->
                    val isWorkshop = loc.zoneHint == LocationZone.WORKSHOP_BATTERIES
                    val icon = when {
                        isGrocy -> Icons.Default.LocationOn
                        isWorkshop -> Icons.Default.BatteryChargingFull
                        else -> Icons.Default.Home
                    }
                    val accent = if (isWorkshop) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    ZoneSummaryCard(
                        title = loc.name,
                        count = loc.itemCount,
                        lowCount = loc.lowCount,
                        selected = uiState.selectedLocationId == loc.id,
                        accentColor = accent,
                        icon = icon,
                        onClick = { onSelectLocation(loc.id) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("location_tab_${loc.id}"),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZoneSummaryCard(
                    title = "All",
                    count = uiState.visibleScopeCount,
                    lowCount = uiState.lowStockItems.size,
                    selected = uiState.selectedLocationId == null,
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.Inventory2,
                    onClick = { onSelectLocation(null) },
                    modifier = Modifier
                        .widthIn(min = 104.dp, max = 148.dp)
                        .testTag("zone_tab_all"),
                )
                locations.forEach { loc ->
                    val isWorkshop = loc.zoneHint == LocationZone.WORKSHOP_BATTERIES
                    val accent = if (isWorkshop) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    ZoneSummaryCard(
                        title = loc.name,
                        count = loc.itemCount,
                        lowCount = loc.lowCount,
                        selected = uiState.selectedLocationId == loc.id,
                        accentColor = accent,
                        icon = Icons.Default.LocationOn,
                        onClick = { onSelectLocation(loc.id) },
                        modifier = Modifier
                            .widthIn(min = 116.dp, max = 168.dp)
                            .testTag("location_tab_${loc.id}"),
                    )
                }
            }
        }

        // Contextual editorial banner for House or Workshop in Firestore mode
        AnimatedVisibility(visible = !isGrocy && uiState.selectedZoneFilter != null) {
            val zone = uiState.selectedZoneFilter ?: LocationZone.HOUSE_GROCERIES
            val bannerRes = if (zone == LocationZone.HOUSE_GROCERIES) {
                R.drawable.img_house_pantry_banner
            } else {
                R.drawable.img_workshop_battery_banner
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(18.dp)),
            ) {
                AsyncImage(
                    model = bannerRes,
                    contentDescription = zone.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.22f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = zone.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        text = zone.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoneSummaryCard(
    title: String,
    count: Int,
    lowCount: Int,
    selected: Boolean,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                if (lowCount > 0) {
                    Text(
                        text = "$lowCount low",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryItemCard(
    item: InventoryItem,
    isGrocyMode: Boolean,
    expiringSoonDays: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onClick: () -> Unit,
) {
    val isWorkshop = item.zone == LocationZone.WORKSHOP_BATTERIES
    val zoneTint = if (isWorkshop) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val borderColor = when {
        item.doNotBuy -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        item.isOutOfStock -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        item.isLowStock -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("inventory_item_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Product photo (from Grocy or catalog lookup) with zone/location fallback
                val fallbackBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(zoneTint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when {
                                !item.locationName.isNullOrBlank() -> Icons.Default.Inventory2
                                isWorkshop -> Icons.Default.BatteryChargingFull
                                else -> Icons.Default.Home
                            },
                            contentDescription = item.effectiveLocationName,
                            tint = zoneTint,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                if (!item.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        loading = { fallbackBadge() },
                        error = { fallbackBadge() },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    fallbackBadge()
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val categoryLabel = when {
                        !item.productGroupName.isNullOrBlank() -> item.productGroupName
                        isGrocyMode -> "Ungrouped"
                        else -> item.category.displayName
                    }
                    val subtitleParts = buildList {
                        if (item.brand.isNotBlank()) add(item.brand)
                        if (!item.locationName.isNullOrBlank()) add(item.locationName)
                        add(categoryLabel)
                    }
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!item.barcode.isNullOrBlank()) {
                            Text(
                                text = item.barcode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.doNotBuy) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("item_do_not_buy_badge_${item.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.do_not_buy_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                        if (item.isOutOfStock || item.isLowStock) {
                            Surface(
                                color = if (item.isOutOfStock) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = if (item.isOutOfStock) "OUT OF STOCK" else "LOW STOCK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.isOutOfStock) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (ExpirationHelper.isExpiringSoon(item, expiringSoonDays)) {
                            val expDays = ExpirationHelper.daysUntilExpiration(item.bestBeforeDate) ?: 0
                            val isExpired = expDays < 0
                            Surface(
                                color = if (isExpired) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("item_expiring_badge_${item.id}"),
                            ) {
                                Text(
                                    text = ExpirationHelper.formatExpirationLabel(expDays).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isExpired) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                // Tactile - qty + stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onDecrement,
                        enabled = item.quantity > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("item_dec_${item.id}"),
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Consume one ${item.name}")
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(40.dp),
                    ) {
                        Text(
                            text = item.quantity.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = item.unit,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(
                        onClick = onIncrement,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("item_inc_${item.id}"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Purchase one ${item.name}")
                    }
                }
            }

            if (item.lowStockThreshold > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val targetMax = (item.lowStockThreshold * 2).coerceAtLeast(4).toFloat()
                val progress = (item.quantity / targetMax).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    color = when {
                        item.isOutOfStock -> MaterialTheme.colorScheme.error
                        item.isLowStock -> MaterialTheme.colorScheme.secondary
                        else -> zoneTint
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

@Composable
private fun InventoryEmptyCard(
    hasAnyItems: Boolean,
    showingOutOfStock: Boolean,
    outOfStockCount: Int,
    selectedLocationId: String?,
    onShowAll: () -> Unit,
    onOpenScanner: () -> Unit,
    onAddManualItem: (String?) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_inventory,
                contentDescription = "Empty inventory illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "Nothing currently in stock"
                } else if (hasAnyItems) {
                    "No matching items"
                } else {
                    "Your Bazel inventory is empty"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "Only in-stock items are shown by default ($outOfStockCount out of stock)."
                } else if (hasAnyItems) {
                    "Try clearing your search or category filter."
                } else {
                    "Scan any grocery or battery barcode with your camera—Bazel looks up unknown items and organizes them into your locations."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasAnyItems && !showingOutOfStock) {
                OutlinedButton(
                    onClick = onShowAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_show_all_button"),
                ) {
                    Text("Show all items")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpenScanner,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_scan_button"),
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Barcode")
                }
                OutlinedButton(
                    onClick = { onAddManualItem(selectedLocationId) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_manual_add_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Item")
                }
            }
        }
    }
}
