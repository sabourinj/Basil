package com.basil.grocyscanner.ui.screens

import androidx.compose.foundation.layout.RowScope
import com.basil.grocyscanner.ui.components.clearFocusOnKeyboardClose
import com.basil.grocyscanner.ui.components.clearFocusOnTap
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.remember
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
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.domain.model.LifespanState
import com.basil.grocyscanner.domain.model.LifespanStatus
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.ui.theme.BasilGreenDarkText
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.ui.components.bleedHorizontally
import com.basil.grocyscanner.ui.components.trimVertically

@Composable
fun InventoryScreen(
    uiState: BasilUiState,
    onSelectLocation: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleLowStockOnly: () -> Unit,
    onToggleShowOutOfStock: () -> Unit,
    // Clears every filter and the search, out of stock included
    onShowAllItems: () -> Unit = onToggleShowOutOfStock,
    onOpenProduct: (StockGroup) -> Unit,
    onOpenScanner: () -> Unit,
    onAddManualItem: (String?) -> Unit,
    onRefreshBackend: () -> Unit,
    // Opens the camera to search by barcode; null on hardware scanner devices, where a scan searches
    onScanSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
      Column(
          modifier = Modifier
              .widthIn(max = 720.dp)
              .fillMaxSize()
              // A tap anywhere else lets go of the search
              .clearFocusOnTap(),
      ) {
        // Pinned, not part of the list: it stays put while the list scrolls, in the same
        // spot as the barcode field on Scan (12dp under the header, 16dp in from each side)
        StockSearchField(
            uiState = uiState,
            onSearchQueryChange = onSearchQueryChange,
            onOpenProduct = onOpenProduct,
            onScanSearch = onScanSearch,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // Every gap down the screen is 12dp, the first one included
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                BasilHeaderSection(
                    uiState = uiState,
                    onSelectLocation = onSelectLocation,
                    onRefreshBackend = onRefreshBackend,
                )
            }

            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Category / Grocy product group & low-stock chips
                    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
                    val availableCategories: List<InventoryCategoryOption> = uiState.categories
                    // The chips' 8dp of touch padding above and below is trimmed from the layout
                    // (the touch target stays), so the gaps around this row match the others
                    Row(
                        modifier = Modifier
                            .trimVertically(8.dp)
                            .bleedHorizontally(16.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Which stock the list shows: what's on hand, or everything Grocy knows
                        FilterChip(
                            selected = uiState.showOutOfStock,
                            onClick = onToggleShowOutOfStock,
                            label = {
                                Text(
                                    if (uiState.showOutOfStock) "All items" else "In stock",
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (uiState.showOutOfStock) Icons.Default.Inventory2 else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("inventory_show_all_toggle"),
                        )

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
                        onShowAll = onShowAllItems,
                        onOpenScanner = onOpenScanner,
                        onAddManualItem = onAddManualItem,
                    )
                }
            } else {
                // One card per product, however many locations hold it
                items(
                    items = StockGroup.of(uiState.filteredItems),
                    key = { it.productKey },
                ) { group ->
                    InventoryItemCard(
                        group = group,
                        isGrocyMode = uiState.settings.backendMode == DatabaseBackendMode.GROCY,
                        expiringSoonDays = uiState.settings.expiringSoonDays,
                        onClick = { onOpenProduct(group) },
                    )
                }
                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
      }
    }
}

/**
 * The Stock search. The list below narrows as you type; matching products also drop down
 * under the field, and picking one opens its stock sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockSearchField(
    uiState: BasilUiState,
    onSearchQueryChange: (String) -> Unit,
    onOpenProduct: (StockGroup) -> Unit,
    onScanSearch: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val query = uiState.searchQuery
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    // The text a product was picked at: no list again until the text changes
    var pickedAt by remember { mutableStateOf<String?>(null) }
    // Plenty to scroll through; the list itself stays a handful of rows tall
    val suggestions = remember(query, uiState.allItems) { StockGroup.suggest(uiState.allItems, query, limit = 50) }
    // Typing a product's whole name needs no list to pick it from
    val onlyExact = suggestions.size == 1 && suggestions[0].primary.name.equals(query.trim(), ignoreCase = true)
    val expanded = focused && query != pickedAt && suggestions.isNotEmpty() && !onlyExact

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = {}, modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    when {
                        focused -> "A product's name, or every barcode digit"
                        onScanSearch != null -> "Search or scan a barcode"
                        else -> "Search, or scan to look up"
                    },
                    maxLines = 1,
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                // One at a time: the scanner while the field is empty, then the X to clear it
                Row {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    } else if (onScanSearch != null) {
                        IconButton(onClick = onScanSearch) {
                            Icon(
                                Icons.Default.QrCodeScanner,
                                contentDescription = "Scan a barcode to look it up",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .onFocusChanged { focused = it.isFocused }
                .clearFocusOnKeyboardClose()
                .testTag("inventory_search_input"),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { focusManager.clearFocus() },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.heightIn(max = 340.dp).testTag("inventory_search_suggestions"),
        ) {
            suggestions.forEach { group ->
                val detail = if (group.isOutOfStock) {
                    "Out of stock"
                } else {
                    listOfNotNull("${group.quantity} ${group.unit}".trim(), group.locationSummary).joinToString(" · ")
                }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                highlightMatch(group.primary.name, query.trim()),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (group.isOutOfStock) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onClick = {
                        pickedAt = query
                        focusManager.clearFocus()
                        onOpenProduct(group)
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier.testTag("inventory_search_suggestion_${group.productKey}"),
                )
            }
        }
    }
}

/** [name] with the typed part in bold, so it's clear why each product came up. */
private fun highlightMatch(name: String, query: String): AnnotatedString = buildAnnotatedString {
    val at = if (query.isEmpty()) -1 else name.indexOf(query, ignoreCase = true)
    if (at < 0) {
        append(name)
    } else {
        append(name.substring(0, at))
        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(name.substring(at, at + query.length)) }
        append(name.substring(at + query.length))
    }
}

@Composable
private fun BasilHeaderSection(
    uiState: BasilUiState,
    onSelectLocation: (String?) -> Unit,
    onRefreshBackend: () -> Unit,
) {
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Location switcher cards (All + each Grocy location)
        val locations = uiState.stockLocations
        if (locations.size <= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZoneSummaryCard(
                    title = "All",
                    count = uiState.searchScopeCount,
                    lowCount = uiState.searchLowCount,
                    selected = uiState.selectedLocationId == null,
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.Inventory2,
                    onClick = { onSelectLocation(null) },
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("zone_tab_all"),
                )
                locations.forEach { loc ->
                    ZoneSummaryCard(
                        title = loc.name,
                        count = loc.itemCount,
                        lowCount = loc.lowCount,
                        selected = uiState.selectedLocationId == loc.id,
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Default.LocationOn,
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
                    .bleedHorizontally(16.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZoneSummaryCard(
                    title = "All",
                    count = uiState.searchScopeCount,
                    lowCount = uiState.searchLowCount,
                    selected = uiState.selectedLocationId == null,
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.Inventory2,
                    onClick = { onSelectLocation(null) },
                    modifier = Modifier
                        .widthIn(min = 104.dp, max = 148.dp)
                        .testTag("zone_tab_all"),
                )
                locations.forEach { loc ->
                    ZoneSummaryCard(
                        title = loc.name,
                        count = loc.itemCount,
                        lowCount = loc.lowCount,
                        selected = uiState.selectedLocationId == loc.id,
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Default.LocationOn,
                        onClick = { onSelectLocation(loc.id) },
                        modifier = Modifier
                            .widthIn(min = 116.dp, max = 168.dp)
                            .testTag("location_tab_${loc.id}"),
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

@Composable
private fun InventoryItemCard(
    group: StockGroup,
    isGrocyMode: Boolean,
    expiringSoonDays: Int,
    onClick: () -> Unit,
) {
    val item = group.primary
    // Due date and lifespan come from whichever location's stock is due soonest
    val due = group.soonestDue ?: item
    val badgeTint = MaterialTheme.colorScheme.primary
    val lifespan = remember(due.purchasedDate, due.bestBeforeDate, expiringSoonDays) {
        LifespanState.compute(
            purchasedDate = due.purchasedDate,
            dueDate = due.bestBeforeDate,
            warningDays = expiringSoonDays,
        )
    }
    val borderColor = when {
        group.doNotBuy -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        group.isOutOfStock -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        group.isLowStock -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("inventory_item_card_${group.productKey}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Product photo (from Grocy or catalog lookup) with a plain fallback badge
                val fallbackBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeTint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = item.effectiveLocationName,
                            tint = badgeTint,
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val categoryLabel = when {
                        !item.productGroupName.isNullOrBlank() -> item.productGroupName
                        isGrocyMode -> "Ungrouped"
                        else -> item.category.displayName
                    }
                    val subtitleParts = buildList {
                        group.locationSummary?.let { add(it) }
                        add(categoryLabel)
                    }
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // One line: the count, then the status chips together
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${group.quantity} ${group.unit}".trim(),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("item_qty_${group.productKey}"),
                        )
                        if (group.doNotBuy) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("item_do_not_buy_badge_${group.productKey}"),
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
                        if (group.openedQuantity > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("item_opened_badge_${group.productKey}"),
                            ) {
                                Text(
                                    text = if (group.quantity > 1) "${group.openedQuantity} OPENED" else "OPENED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (group.isOutOfStock || group.isLowStock) {
                            Surface(
                                color = if (group.isOutOfStock) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = if (group.isOutOfStock) "OUT OF STOCK" else "LOW STOCK",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (group.isOutOfStock) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        // With a lifespan bar, the bar's own label carries the due date instead
                        if (lifespan == null && ExpirationHelper.isExpiringSoon(due, expiringSoonDays)) {
                            val expDays = ExpirationHelper.daysUntilExpiration(due.bestBeforeDate) ?: 0
                            val isExpired = expDays < 0
                            Surface(
                                color = if (isExpired) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("item_expiring_badge_${group.productKey}"),
                            ) {
                                Text(
                                    text = ExpirationHelper.formatExpirationLabel(expDays).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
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
            }

            // Lifespan: how much of the time from purchase to due date has passed
            if (lifespan != null) {
                val lifespanColor = when (lifespan.status) {
                    LifespanStatus.FRESH -> MaterialTheme.colorScheme.secondary
                    LifespanStatus.ENDING_SOON -> LifespanWarningAmber
                    LifespanStatus.DUE -> MaterialTheme.colorScheme.error
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("item_lifespan_${group.productKey}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { lifespan.fraction },
                        color = lifespanColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        // One continuous bar: no gap or end dot
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Text(
                        text = lifespan.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = lifespanColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private val LifespanWarningAmber = Color(0xFFFFB74D)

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
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "No matching stock found"
                } else if (hasAnyItems) {
                    "No matching items"
                } else {
                    "Your Basil inventory is empty"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "Only in-stock items are shown by default ($outOfStockCount out of stock)."
                } else if (hasAnyItems) {
                    "Try clearing your search or category filter."
                } else {
                    "Scan any barcode with your camera—Basil looks up unknown items and organizes them into your locations."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // With products in Grocy, a filter or the search hid them all: undoing that is
            // the likely next step, so it's the highlighted button
            if (hasAnyItems) {
                Button(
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
                val scanContent: @Composable RowScope.() -> Unit = {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Barcode")
                }
                val scanModifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_scan_button")
                if (hasAnyItems) {
                    OutlinedButton(onClick = onOpenScanner, modifier = scanModifier, content = scanContent)
                } else {
                    Button(onClick = onOpenScanner, modifier = scanModifier, content = scanContent)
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
