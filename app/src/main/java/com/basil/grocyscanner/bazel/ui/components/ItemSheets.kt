package com.basil.grocyscanner.bazel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.domain.model.ExpirationHelper
import com.basil.grocyscanner.bazel.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.InventoryLocationOption
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.LocationZone
import com.basil.grocyscanner.bazel.domain.model.LookupSource
import com.basil.grocyscanner.bazel.domain.model.NewItemDraft
import com.basil.grocyscanner.bazel.domain.model.SmartOptionRanker
import com.basil.grocyscanner.bazel.domain.model.UNGROUPED_CATEGORY_ID

private const val COMPACT_CHIP_THRESHOLD = 5
private const val COMPACT_SUGGESTED_COUNT = 4

private data class PickerOptionItem(
    val id: String?,
    val label: String,
    val subtitle: String? = null,
    val count: Int = 0,
    val testTag: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewItemDraftSheet(
    draft: NewItemDraft,
    availableLocations: List<InventoryLocationOption>,
    availableCategories: List<InventoryCategoryOption>,
    isGrocyMode: Boolean,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onTextChange: (name: String, brand: String, notes: String) -> Unit,
    onLocationChange: (InventoryLocationOption) -> Unit,
    onCategoryChange: (LocationZone, ItemCategory) -> Unit,
    onProductGroupChange: (InventoryCategoryOption?) -> Unit,
    onNumbersChange: (quantity: Int, unit: String, threshold: Int, barcode: String?) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLocationPicker by remember { mutableStateOf(false) }
    var showGroupPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val effectiveLocationId = draft.locationId ?: availableLocations.firstOrNull()?.id
    val realGrocyGroups = remember(availableCategories) {
        availableCategories.filter { it.id != UNGROUPED_CATEGORY_ID }
    }
    val zoneCategories = remember(draft.zone) {
        ItemCategory.forZone(draft.zone)
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Source header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (draft.barcode != null) "Add Scanned Item" else "New Inventory Item",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SourceBadge(source = draft.source)
                    }
                    if (!draft.imageUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = draft.imageUrl,
                            contentDescription = draft.name.ifBlank { "Product preview" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                }

                if (!draft.lookupWarning.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = draft.lookupWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Auto-categorization banner
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        val bannerLocationLabel = draft.locationName?.takeIf { it.isNotBlank() } ?: draft.zone.displayName
                        val bannerGroupLabel = if (isGrocyMode) {
                            draft.productGroupName?.takeIf { it.isNotBlank() } ?: "Ungrouped"
                        } else {
                            draft.category.displayName
                        }
                        Text(
                            text = "$bannerLocationLabel → $bannerGroupLabel (${draft.categorizationReason})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onTextChange(it, draft.brand, draft.notes) },
                    label = { Text("Item Name *") },
                    placeholder = { Text("e.g., Duracell AA 16-Pack or Oat Milk") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_name_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = draft.brand,
                        onValueChange = { onTextChange(draft.name, it, draft.notes) },
                        label = { Text("Brand") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("draft_brand_input"),
                    )
                    OutlinedTextField(
                        value = draft.barcode.orEmpty(),
                        onValueChange = {
                            onNumbersChange(draft.quantity, draft.unit, draft.lowStockThreshold, it)
                        },
                        label = { Text("Barcode") },
                        leadingIcon = {
                            Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("draft_barcode_input"),
                    )
                }

                // Dynamic Grocy location picker or Firestore zone picker
                if (isGrocyMode && availableLocations.isNotEmpty()) {
                    val rankedLocations = remember(
                        draft.name,
                        draft.brand,
                        draft.notes,
                        draft.category,
                        draft.zone,
                        availableLocations,
                        effectiveLocationId,
                    ) {
                        if (availableLocations.size <= COMPACT_CHIP_THRESHOLD) {
                            availableLocations
                        } else {
                            SmartOptionRanker.rankLocations(
                                itemName = draft.name,
                                brand = draft.brand,
                                notes = draft.notes,
                                category = draft.category,
                                zone = draft.zone,
                                allLocations = availableLocations,
                                selectedLocationId = effectiveLocationId,
                                maxCount = COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Grocy Location",
                        totalCount = availableLocations.size,
                        isTrimmed = availableLocations.size > COMPACT_CHIP_THRESHOLD,
                        visibleOptions = rankedLocations.map { loc ->
                            PickerOptionItem(
                                id = loc.id,
                                label = loc.name,
                                subtitle = loc.description.takeIf { it.isNotBlank() },
                                count = loc.itemCount,
                                testTag = "draft_grocy_location_${loc.id}",
                            )
                        },
                        selectedId = effectiveLocationId,
                        leadingIcon = Icons.Default.LocationOn,
                        allButtonTestTag = "draft_location_all_button",
                        onSelect = { selected ->
                            availableLocations.firstOrNull { it.id == selected.id }?.let(onLocationChange)
                        },
                        onOpenAll = { showLocationPicker = true },
                    )
                } else {
                    Text("Location Zone", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LocationZone.entries.forEach { zone ->
                            val selected = draft.zone == zone
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val firstCat = ItemCategory.forZone(zone).first()
                                    onCategoryChange(zone, firstCat)
                                },
                                label = { Text(zone.displayName) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (zone == LocationZone.HOUSE_GROCERIES) {
                                            Icons.Default.Home
                                        } else {
                                            Icons.Default.BatteryChargingFull
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                modifier = Modifier.testTag("draft_zone_${zone.name.lowercase()}"),
                            )
                        }
                    }
                }

                // Grocy Product Group picker or Firestore Category picker
                if (isGrocyMode) {
                    val isUngrouped = draft.productGroupId.isNullOrBlank() ||
                        draft.productGroupId == UNGROUPED_CATEGORY_ID
                    val selectedGroupId = if (isUngrouped) null else draft.productGroupId
                    val rankedGroups = remember(
                        draft.name,
                        draft.brand,
                        draft.notes,
                        draft.category,
                        realGrocyGroups,
                        selectedGroupId,
                    ) {
                        if (realGrocyGroups.size <= COMPACT_SUGGESTED_COUNT) {
                            realGrocyGroups
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = draft.name,
                                brand = draft.brand,
                                notes = draft.notes,
                                category = draft.category,
                                allGroups = realGrocyGroups,
                                selectedGroupId = selectedGroupId,
                                maxCount = if (isUngrouped) COMPACT_SUGGESTED_COUNT - 1 else COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    val groupChips = buildList {
                        if (isUngrouped || realGrocyGroups.size <= COMPACT_SUGGESTED_COUNT) {
                            add(
                                PickerOptionItem(
                                    id = null,
                                    label = "Ungrouped",
                                    testTag = "draft_grocy_group_ungrouped",
                                ),
                            )
                        }
                        rankedGroups.forEach { group ->
                            add(
                                PickerOptionItem(
                                    id = group.id,
                                    label = group.name,
                                    count = group.itemCount,
                                    testTag = "draft_grocy_group_${group.id}",
                                ),
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Product Group",
                        totalCount = realGrocyGroups.size + 1,
                        isTrimmed = realGrocyGroups.size > COMPACT_SUGGESTED_COUNT,
                        visibleOptions = groupChips,
                        selectedId = selectedGroupId,
                        allButtonTestTag = "draft_group_all_button",
                        onSelect = { selected ->
                            if (selected.id == null) {
                                onProductGroupChange(null)
                            } else {
                                realGrocyGroups.firstOrNull { it.id == selected.id }?.let(onProductGroupChange)
                            }
                        },
                        onOpenAll = { showGroupPicker = true },
                    )
                } else {
                    val catOptions = remember(zoneCategories) {
                        zoneCategories.map { cat ->
                            InventoryCategoryOption(
                                id = cat.name,
                                name = cat.displayName,
                                zoneHint = cat.zone,
                            )
                        }
                    }
                    val rankedCats = remember(
                        draft.name,
                        draft.brand,
                        draft.notes,
                        draft.category,
                        catOptions,
                    ) {
                        if (catOptions.size <= COMPACT_CHIP_THRESHOLD) {
                            catOptions
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = draft.name,
                                brand = draft.brand,
                                notes = draft.notes,
                                category = draft.category,
                                allGroups = catOptions,
                                selectedGroupId = draft.category.name,
                                maxCount = COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Category",
                        totalCount = catOptions.size,
                        isTrimmed = catOptions.size > COMPACT_CHIP_THRESHOLD,
                        visibleOptions = rankedCats.map { opt ->
                            PickerOptionItem(id = opt.id, label = opt.name)
                        },
                        selectedId = draft.category.name,
                        allButtonTestTag = "draft_category_all_button",
                        onSelect = { selected ->
                            zoneCategories.firstOrNull { it.name == selected.id }?.let { cat ->
                                onCategoryChange(draft.zone, cat)
                            }
                        },
                        onOpenAll = { showCategoryPicker = true },
                    )
                }

                // Quantity & Low-stock threshold steppers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuantityStepperBox(
                        label = "Quantity",
                        value = draft.quantity,
                        onValueChange = { newQty ->
                            onNumbersChange(newQty, draft.unit, draft.lowStockThreshold, draft.barcode)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    QuantityStepperBox(
                        label = "Low Alert At",
                        value = draft.lowStockThreshold,
                        onValueChange = { newThresh ->
                            onNumbersChange(draft.quantity, draft.unit, newThresh, draft.barcode)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = draft.unit,
                        onValueChange = {
                            onNumbersChange(draft.quantity, it, draft.lowStockThreshold, draft.barcode)
                        },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.42f),
                    )
                    OutlinedTextField(
                        value = draft.notes,
                        onValueChange = { onTextChange(draft.name, draft.brand, it) },
                        label = { Text("Notes / Size") },
                        singleLine = true,
                        modifier = Modifier.weight(0.58f),
                    )
                }
            }

            // Sticky bottom bar so Cancel/Save and errors stay reachable at any scroll position
            StickySheetActionFooter(
                errorMessage = errorMessage,
                isSaving = isSaving,
                saveEnabled = draft.name.isNotBlank(),
                saveLabel = stringResource(R.string.save_item_action),
                cancelTestTag = "draft_cancel_button",
                saveTestTag = "draft_save_button",
                onCancel = onDismiss,
                onSave = onSave,
            )
        }
    }

    if (showLocationPicker) {
        OptionSearchPickerDialog(
            title = "Select Grocy Location",
            searchPlaceholder = "Search locations…",
            options = availableLocations.map { loc ->
                PickerOptionItem(
                    id = loc.id,
                    label = loc.name,
                    subtitle = loc.description.takeIf { it.isNotBlank() },
                    count = loc.itemCount,
                )
            },
            selectedId = effectiveLocationId,
            onSelect = { selected ->
                availableLocations.firstOrNull { it.id == selected.id }?.let(onLocationChange)
                showLocationPicker = false
            },
            onDismiss = { showLocationPicker = false },
        )
    }

    if (showGroupPicker) {
        val isUngrouped = draft.productGroupId.isNullOrBlank() ||
            draft.productGroupId == UNGROUPED_CATEGORY_ID
        OptionSearchPickerDialog(
            title = "Select Product Group",
            searchPlaceholder = "Search product groups…",
            options = buildList {
                add(PickerOptionItem(id = null, label = "Ungrouped", subtitle = "No product group"))
                realGrocyGroups.forEach { group ->
                    add(
                        PickerOptionItem(
                            id = group.id,
                            label = group.name,
                            count = group.itemCount,
                        ),
                    )
                }
            },
            selectedId = if (isUngrouped) null else draft.productGroupId,
            onSelect = { selected ->
                if (selected.id == null) {
                    onProductGroupChange(null)
                } else {
                    realGrocyGroups.firstOrNull { it.id == selected.id }?.let(onProductGroupChange)
                }
                showGroupPicker = false
            },
            onDismiss = { showGroupPicker = false },
        )
    }

    if (showCategoryPicker) {
        OptionSearchPickerDialog(
            title = "Select Category",
            searchPlaceholder = "Search categories…",
            options = zoneCategories.map { cat ->
                PickerOptionItem(id = cat.name, label = cat.displayName)
            },
            selectedId = draft.category.name,
            onSelect = { selected ->
                zoneCategories.firstOrNull { it.name == selected.id }?.let { cat ->
                    onCategoryChange(draft.zone, cat)
                }
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditItemSheet(
    item: InventoryItem,
    availableLocations: List<InventoryLocationOption>,
    availableCategories: List<InventoryCategoryOption>,
    isGrocyMode: Boolean,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onSave: (InventoryItem) -> Unit,
    onDelete: (InventoryItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(item.id) { mutableStateOf(item.name) }
    var brand by remember(item.id) { mutableStateOf(item.brand) }
    var zone by remember(item.id) { mutableStateOf(item.zone) }
    var locationId by remember(item.id) { mutableStateOf(item.locationId) }
    var locationName by remember(item.id) { mutableStateOf(item.locationName) }
    var productGroupId by remember(item.id) { mutableStateOf(item.productGroupId) }
    var productGroupName by remember(item.id) { mutableStateOf(item.productGroupName) }
    var category by remember(item.id) { mutableStateOf(item.category) }
    var quantity by remember(item.id) { mutableIntStateOf(item.quantity) }
    var threshold by remember(item.id) { mutableIntStateOf(item.lowStockThreshold) }
    var unit by remember(item.id) { mutableStateOf(item.unit) }
    var notes by remember(item.id) { mutableStateOf(item.notes) }

    var showLocationPicker by remember { mutableStateOf(false) }
    var showGroupPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val realGrocyGroups = remember(availableCategories) {
        availableCategories.filter { it.id != UNGROUPED_CATEGORY_ID }
    }
    val zoneCategories = remember(zone) {
        ItemCategory.forZone(zone)
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!item.imageUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = item.imageUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                        Column {
                            Text("Edit Item", style = MaterialTheme.typography.headlineSmall)
                            if (!item.barcode.isNullOrBlank()) {
                                Text(
                                    text = "Barcode: ${item.barcode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val expiryDays = remember(item.bestBeforeDate) {
                                ExpirationHelper.daysUntilExpiration(item.bestBeforeDate)
                            }
                            if (item.bestBeforeDate != null && expiryDays != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Event,
                                        contentDescription = null,
                                        tint = if (expiryDays < 0) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "${item.bestBeforeDate} · ${ExpirationHelper.formatExpirationLabel(expiryDays)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (expiryDays < 0) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = { onDelete(item) },
                        enabled = !isSaving,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("edit_delete_button"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.delete_action))
                    }
                }

                if (item.doNotBuy) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_do_not_buy_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = stringResource(R.string.do_not_buy_badge),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.do_not_buy_edit_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Brand") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isGrocyMode && availableLocations.isNotEmpty()) {
                    val rankedLocations = remember(
                        name,
                        brand,
                        notes,
                        category,
                        zone,
                        availableLocations,
                        locationId,
                    ) {
                        if (availableLocations.size <= COMPACT_CHIP_THRESHOLD) {
                            availableLocations
                        } else {
                            SmartOptionRanker.rankLocations(
                                itemName = name,
                                brand = brand,
                                notes = notes,
                                category = category,
                                zone = zone,
                                allLocations = availableLocations,
                                selectedLocationId = locationId,
                                maxCount = COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Grocy Location",
                        totalCount = availableLocations.size,
                        isTrimmed = availableLocations.size > COMPACT_CHIP_THRESHOLD,
                        visibleOptions = rankedLocations.map { loc ->
                            PickerOptionItem(
                                id = loc.id,
                                label = loc.name,
                                subtitle = loc.description.takeIf { it.isNotBlank() },
                                count = loc.itemCount,
                                testTag = "edit_grocy_location_${loc.id}",
                            )
                        },
                        selectedId = locationId,
                        leadingIcon = Icons.Default.LocationOn,
                        allButtonTestTag = "edit_location_all_button",
                        onSelect = { selected ->
                            availableLocations.firstOrNull { it.id == selected.id }?.let { loc ->
                                locationId = loc.id
                                locationName = loc.name
                                zone = loc.zoneHint
                            }
                        },
                        onOpenAll = { showLocationPicker = true },
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LocationZone.entries.forEach { z ->
                            FilterChip(
                                selected = zone == z,
                                onClick = {
                                    zone = z
                                    if (category.zone != z) {
                                        category = ItemCategory.forZone(z).first()
                                    }
                                },
                                label = { Text(z.displayName) },
                            )
                        }
                    }
                }

                if (isGrocyMode) {
                    val isUngrouped = productGroupId.isNullOrBlank()
                    val rankedGroups = remember(
                        name,
                        brand,
                        notes,
                        category,
                        realGrocyGroups,
                        productGroupId,
                    ) {
                        if (realGrocyGroups.size <= COMPACT_SUGGESTED_COUNT) {
                            realGrocyGroups
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = name,
                                brand = brand,
                                notes = notes,
                                category = category,
                                allGroups = realGrocyGroups,
                                selectedGroupId = productGroupId,
                                maxCount = if (isUngrouped) COMPACT_SUGGESTED_COUNT - 1 else COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    val groupChips = buildList {
                        if (isUngrouped || realGrocyGroups.size <= COMPACT_SUGGESTED_COUNT) {
                            add(
                                PickerOptionItem(
                                    id = null,
                                    label = "Ungrouped",
                                    testTag = "edit_grocy_group_ungrouped",
                                ),
                            )
                        }
                        rankedGroups.forEach { group ->
                            add(
                                PickerOptionItem(
                                    id = group.id,
                                    label = group.name,
                                    count = group.itemCount,
                                    testTag = "edit_grocy_group_${group.id}",
                                ),
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Product Group",
                        totalCount = realGrocyGroups.size + 1,
                        isTrimmed = realGrocyGroups.size > COMPACT_SUGGESTED_COUNT,
                        visibleOptions = groupChips,
                        selectedId = if (isUngrouped) null else productGroupId,
                        allButtonTestTag = "edit_group_all_button",
                        onSelect = { selected ->
                            if (selected.id == null) {
                                productGroupId = null
                                productGroupName = null
                            } else {
                                realGrocyGroups.firstOrNull { it.id == selected.id }?.let { group ->
                                    productGroupId = group.id
                                    productGroupName = group.name
                                }
                            }
                        },
                        onOpenAll = { showGroupPicker = true },
                    )
                } else {
                    val catOptions = remember(zoneCategories) {
                        zoneCategories.map { cat ->
                            InventoryCategoryOption(
                                id = cat.name,
                                name = cat.displayName,
                                zoneHint = cat.zone,
                            )
                        }
                    }
                    val rankedCats = remember(
                        name,
                        brand,
                        notes,
                        category,
                        catOptions,
                    ) {
                        if (catOptions.size <= COMPACT_CHIP_THRESHOLD) {
                            catOptions
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = name,
                                brand = brand,
                                notes = notes,
                                category = category,
                                allGroups = catOptions,
                                selectedGroupId = category.name,
                                maxCount = COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Category",
                        totalCount = catOptions.size,
                        isTrimmed = catOptions.size > COMPACT_CHIP_THRESHOLD,
                        visibleOptions = rankedCats.map { opt ->
                            PickerOptionItem(id = opt.id, label = opt.name)
                        },
                        selectedId = category.name,
                        allButtonTestTag = "edit_category_all_button",
                        onSelect = { selected ->
                            zoneCategories.firstOrNull { it.name == selected.id }?.let { cat ->
                                category = cat
                            }
                        },
                        onOpenAll = { showCategoryPicker = true },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuantityStepperBox(
                        label = "In Stock",
                        value = quantity,
                        onValueChange = { quantity = it },
                        modifier = Modifier.weight(1f),
                    )
                    QuantityStepperBox(
                        label = "Low Alert At",
                        value = threshold,
                        onValueChange = { threshold = it },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.4f),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f),
                    )
                }
            }

            // Sticky footer keeps Cancel and Save Changes visible at all times while scrolling
            StickySheetActionFooter(
                errorMessage = errorMessage,
                isSaving = isSaving,
                saveEnabled = name.isNotBlank(),
                saveLabel = "Save Changes",
                cancelTestTag = "edit_cancel_button",
                saveTestTag = "edit_save_button",
                onCancel = onDismiss,
                onSave = {
                    onSave(
                        item.copy(
                            name = name.trim(),
                            brand = brand.trim(),
                            zone = zone,
                            locationId = locationId,
                            locationName = locationName,
                            productGroupId = productGroupId,
                            productGroupName = productGroupName,
                            category = category,
                            quantity = quantity,
                            unit = unit.trim().ifBlank { category.defaultUnit },
                            lowStockThreshold = threshold,
                            notes = notes.trim(),
                        ),
                    )
                },
            )
        }
    }

    if (showLocationPicker) {
        OptionSearchPickerDialog(
            title = "Select Grocy Location",
            searchPlaceholder = "Search locations…",
            options = availableLocations.map { loc ->
                PickerOptionItem(
                    id = loc.id,
                    label = loc.name,
                    subtitle = loc.description.takeIf { it.isNotBlank() },
                    count = loc.itemCount,
                )
            },
            selectedId = locationId,
            onSelect = { selected ->
                availableLocations.firstOrNull { it.id == selected.id }?.let { loc ->
                    locationId = loc.id
                    locationName = loc.name
                    zone = loc.zoneHint
                }
                showLocationPicker = false
            },
            onDismiss = { showLocationPicker = false },
        )
    }

    if (showGroupPicker) {
        OptionSearchPickerDialog(
            title = "Select Product Group",
            searchPlaceholder = "Search product groups…",
            options = buildList {
                add(PickerOptionItem(id = null, label = "Ungrouped", subtitle = "No product group"))
                realGrocyGroups.forEach { group ->
                    add(
                        PickerOptionItem(
                            id = group.id,
                            label = group.name,
                            count = group.itemCount,
                        ),
                    )
                }
            },
            selectedId = productGroupId,
            onSelect = { selected ->
                if (selected.id == null) {
                    productGroupId = null
                    productGroupName = null
                } else {
                    realGrocyGroups.firstOrNull { it.id == selected.id }?.let { group ->
                        productGroupId = group.id
                        productGroupName = group.name
                    }
                }
                showGroupPicker = false
            },
            onDismiss = { showGroupPicker = false },
        )
    }

    if (showCategoryPicker) {
        OptionSearchPickerDialog(
            title = "Select Category",
            searchPlaceholder = "Search categories…",
            options = zoneCategories.map { cat ->
                PickerOptionItem(id = cat.name, label = cat.displayName)
            },
            selectedId = category.name,
            onSelect = { selected ->
                zoneCategories.firstOrNull { it.name == selected.id }?.let { cat ->
                    category = cat
                }
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactSmartPickerSection(
    title: String,
    totalCount: Int,
    isTrimmed: Boolean,
    visibleOptions: List<PickerOptionItem>,
    selectedId: String?,
    leadingIcon: ImageVector? = null,
    allButtonTestTag: String,
    onSelect: (PickerOptionItem) -> Unit,
    onOpenAll: () -> Unit,
) {
    val hiddenCount = (totalCount - visibleOptions.size).coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (isTrimmed) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "Top matches",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (isTrimmed) {
                TextButton(
                    onClick = onOpenAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag(allButtonTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("All ($totalCount)")
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            visibleOptions.forEach { option ->
                val isSelected = option.id == selectedId
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    label = {
                        Text(
                            text = option.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = if (leadingIcon != null) {
                        {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = if (option.testTag != null) {
                        Modifier.testTag(option.testTag)
                    } else {
                        Modifier
                    },
                )
            }
            if (isTrimmed && hiddenCount > 0) {
                AssistChip(
                    onClick = onOpenAll,
                    label = { Text("More (+$hiddenCount)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search all $title options",
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun OptionSearchPickerDialog(
    title: String,
    searchPlaceholder: String,
    options: List<PickerOptionItem>,
    selectedId: String?,
    onSelect: (PickerOptionItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(options, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            options
        } else {
            options.filter {
                it.label.contains(trimmed, ignoreCase = true) ||
                    it.subtitle?.contains(trimmed, ignoreCase = true) == true
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(searchPlaceholder) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("option_picker_search_input"),
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching options for \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filtered, key = { it.id ?: "__null__" }) { option ->
                            val isSelected = option.id == selectedId
                            Surface(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(option) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!option.subtitle.isNullOrBlank()) {
                                            Text(
                                                text = option.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (option.count > 0) {
                                            Text(
                                                text = "${option.count}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        },
    )
}

@Composable
private fun StickySheetActionFooter(
    errorMessage: String?,
    isSaving: Boolean,
    saveEnabled: Boolean,
    saveLabel: String,
    cancelTestTag: String,
    saveTestTag: String,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!errorMessage.isNullOrBlank()) {
                    SheetErrorBanner(message = errorMessage)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag(cancelTestTag),
                    ) {
                        Text(stringResource(R.string.cancel_action))
                    }
                    Button(
                        onClick = onSave,
                        enabled = !isSaving && saveEnabled,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag(saveTestTag),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving…")
                        } else {
                            Text(saveLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_error_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Save error",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun SourceBadge(source: LookupSource) {
    val label = when (source) {
        LookupSource.OpenFoodFacts -> "Looked up via Open Food Facts"
        LookupSource.OpenProductsFacts -> "Looked up via Open Products Facts"
        LookupSource.UpcItemDb -> "Looked up via UPCitemdb"
        LookupSource.LocalDatabase -> "Matched local Bazel item"
        LookupSource.ManualEntry -> "Custom / Manual Entry"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun QuantityStepperBox(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = { onValueChange((value - 1).coerceAtLeast(0)) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                IconButton(
                    onClick = { onValueChange(value + 1) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase $label")
                }
            }
        }
    }
}
