package com.basil.grocyscanner.ui.components

import androidx.compose.material3.Switch
import com.basil.grocyscanner.domain.model.ProductDueRules
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberUpdatedState
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.rememberCameraScanner
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.scan.rememberProductPhotoCapture
import com.basil.grocyscanner.ui.scan.rememberProductPhotoPick
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign
import com.basil.grocyscanner.ui.PromptDialog
import com.basil.grocyscanner.ui.sheetBelowHeader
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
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
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.NO_LOCATION_LABEL
import com.basil.grocyscanner.domain.model.LookupSource
import com.basil.grocyscanner.domain.model.NewItemDraft
import com.basil.grocyscanner.domain.model.SmartOptionRanker
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID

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
    onTextChange: (name: String, notes: String) -> Unit,
    onLocationChange: (InventoryLocationOption) -> Unit,
    onCategoryChange: (ItemCategory) -> Unit,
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

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
    ) {
        ForwardScannerKeys()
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
                        val bannerLocationLabel = draft.locationName?.takeIf { it.isNotBlank() } ?: NO_LOCATION_LABEL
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
                    onValueChange = { onTextChange(it, draft.notes) },
                    label = { Text("Item Name *") },
                    placeholder = { Text("e.g., Oat Milk or Basmati Rice") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_name_input"),
                )

                // Or scan it: the camera pop-up fills the field with what it reads
                val latestDraft by rememberUpdatedState(draft)
                val scanBarcode = rememberCameraScanner(onScan = { code ->
                    val d = latestDraft
                    onNumbersChange(d.quantity, d.unit, d.lowStockThreshold, code.trim())
                })
                val context = LocalContext.current
                val canScan = remember { CameraScanning.hasCamera(context) }
                OutlinedTextField(
                    value = draft.barcode.orEmpty(),
                    onValueChange = {
                        onNumbersChange(draft.quantity, draft.unit, draft.lowStockThreshold, it)
                    },
                    label = { Text("Barcode") },
                    leadingIcon = {
                        Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = if (canScan) {
                        {
                            IconButton(onClick = scanBarcode, modifier = Modifier.testTag("draft_barcode_scan")) {
                                Icon(
                                    Icons.Default.QrCodeScanner,
                                    contentDescription = "Scan the barcode",
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_barcode_input"),
                )

                // Grocy location picker
                if (isGrocyMode && availableLocations.isNotEmpty()) {
                    val rankedLocations = remember(
                        draft.name,
                        draft.notes,
                        draft.category,
                        availableLocations,
                        effectiveLocationId,
                    ) {
                        if (availableLocations.size <= COMPACT_CHIP_THRESHOLD) {
                            availableLocations
                        } else {
                            SmartOptionRanker.rankLocations(
                                itemName = draft.name,
                                notes = draft.notes,
                                category = draft.category,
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
                }

                // Grocy Product Group picker or Firestore Category picker
                if (isGrocyMode) {
                    val isUngrouped = draft.productGroupId.isNullOrBlank() ||
                        draft.productGroupId == UNGROUPED_CATEGORY_ID
                    val selectedGroupId = if (isUngrouped) null else draft.productGroupId
                    val rankedGroups = remember(
                        draft.name,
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
                    val catOptions = remember {
                        ItemCategory.entries.map { cat ->
                            InventoryCategoryOption(
                                id = cat.name,
                                name = cat.displayName,
                            )
                        }
                    }
                    val rankedCats = remember(
                        draft.name,
                        draft.notes,
                        draft.category,
                        catOptions,
                    ) {
                        if (catOptions.size <= COMPACT_CHIP_THRESHOLD) {
                            catOptions
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = draft.name,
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
                            ItemCategory.entries.firstOrNull { it.name == selected.id }?.let { cat ->
                                onCategoryChange(cat)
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
                        onValueChange = { onTextChange(draft.name, it) },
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
            options = ItemCategory.entries.map { cat ->
                PickerOptionItem(id = cat.name, label = cat.displayName)
            },
            selectedId = draft.category.name,
            onSelect = { selected ->
                ItemCategory.entries.firstOrNull { it.name == selected.id }?.let { cat ->
                    onCategoryChange(cat)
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
    // The product's due date rules from Grocy; null hides them (not known yet)
    dueRules: ProductDueRules? = null,
    // The edited product, and its rules as edited (null when they weren't shown)
    onSave: (InventoryItem, ProductDueRules?) -> Unit,
    onDelete: (InventoryItem) -> Unit,
    onDismiss: () -> Unit,
    // A photo taken for the product (its Grocy id, the JPEG's path); null hides the camera
    onPhotoTaken: ((productId: Int, path: String) -> Unit)? = null,
) {
    var rules by remember(item.id, dueRules) { mutableStateOf(dueRules) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(item.id) { mutableStateOf(item.name) }
    // A photo just taken: shown straight away while it goes up to Grocy
    var newPhotoPath by remember(item.id) { mutableStateOf<String?>(null) }
    val photoAdded: (String) -> Unit = { path ->
        item.productKey.toIntOrNull()?.let { id ->
            newPhotoPath = path
            onPhotoTaken?.invoke(id, path)
        }
    }
    val takePhoto = rememberProductPhotoCapture(
        productId = item.productKey.toIntOrNull() ?: -1,
        productName = name.ifBlank { item.name },
        onPhotoTaken = photoAdded,
    )
    val choosePhoto = rememberProductPhotoPick(
        productId = item.productKey.toIntOrNull() ?: -1,
        productName = name.ifBlank { item.name },
        onPhotoTaken = photoAdded,
    )
    var locationId by remember(item.id) { mutableStateOf(item.locationId) }
    var locationName by remember(item.id) { mutableStateOf(item.locationName) }
    var productGroupId by remember(item.id) { mutableStateOf(item.productGroupId) }
    var productGroupName by remember(item.id) { mutableStateOf(item.productGroupName) }
    var category by remember(item.id) { mutableStateOf(item.category) }
    var threshold by remember(item.id) { mutableIntStateOf(item.lowStockThreshold) }
    var notes by remember(item.id) { mutableStateOf(item.notes) }

    var showLocationPicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showGroupPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val realGrocyGroups = remember(availableCategories) {
        availableCategories.filter { it.id != UNGROUPED_CATEGORY_ID }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
    ) {
        ForwardScannerKeys()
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
                // Like the product sheet it opens from: the picture, then what this is
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val productId = item.productKey.toIntOrNull()
                    ProductPhotoTile(
                        imageUrl = item.imageUrl,
                        localPhoto = newPhotoPath,
                        name = name.ifBlank { item.name },
                        onTakePhoto = takePhoto.takeIf { productId != null && onPhotoTaken != null },
                        onChoosePhoto = choosePhoto,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Edit product", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = name.ifBlank { item.name },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { confirmDelete = true },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("edit_delete_button"),
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_action),
                            tint = MaterialTheme.colorScheme.error,
                        )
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

                if (isGrocyMode && availableLocations.isNotEmpty()) {
                    val rankedLocations = remember(
                        name,
                        notes,
                        category,
                        availableLocations,
                        locationId,
                    ) {
                        if (availableLocations.size <= COMPACT_CHIP_THRESHOLD) {
                            availableLocations
                        } else {
                            SmartOptionRanker.rankLocations(
                                itemName = name,
                                notes = notes,
                                category = category,
                                allLocations = availableLocations,
                                selectedLocationId = locationId,
                                maxCount = COMPACT_SUGGESTED_COUNT,
                            )
                        }
                    }

                    CompactSmartPickerSection(
                        title = "Default Location",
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
                            }
                        },
                        onOpenAll = { showLocationPicker = true },
                    )
                }

                if (isGrocyMode) {
                    val isUngrouped = productGroupId.isNullOrBlank()
                    val rankedGroups = remember(
                        name,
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
                    val catOptions = remember {
                        ItemCategory.entries.map { cat ->
                            InventoryCategoryOption(
                                id = cat.name,
                                name = cat.displayName,
                            )
                        }
                    }
                    val rankedCats = remember(
                        name,
                        notes,
                        category,
                        catOptions,
                    ) {
                        if (catOptions.size <= COMPACT_CHIP_THRESHOLD) {
                            catOptions
                        } else {
                            SmartOptionRanker.rankCategories(
                                itemName = name,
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
                            ItemCategory.entries.firstOrNull { it.name == selected.id }?.let { cat ->
                                category = cat
                            }
                        },
                        onOpenAll = { showCategoryPicker = true },
                    )
                }

                // Product master data only: how much is in stock is the stock entries' business
                QuantityStepperBox(
                    label = "Low Alert At",
                    value = threshold,
                    onValueChange = { threshold = it },
                    modifier = Modifier.fillMaxWidth(),
                )

                rules?.let { current -> DueRulesEditor(rules = current, onChange = { rules = it }) }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                            locationId = locationId,
                            locationName = locationName,
                            productGroupId = productGroupId,
                            productGroupName = productGroupName,
                            category = category,
                            lowStockThreshold = threshold,
                            notes = notes.trim(),
                        ),
                        rules,
                    )
                },
            )
        }
    }

    if (confirmDelete) {
        DeleteProductPrompt(
            productName = name.ifBlank { item.name },
            onConfirm = {
                confirmDelete = false
                onDelete(item)
            },
            onCancel = { confirmDelete = false },
        )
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
            options = ItemCategory.entries.map { cat ->
                PickerOptionItem(id = cat.name, label = cat.displayName)
            },
            selectedId = category.name,
            onSelect = { selected ->
                ItemCategory.entries.firstOrNull { it.name == selected.id }?.let { cat ->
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
        LookupSource.Grocy -> "Looked up via Grocy"
        LookupSource.OpenFoodFacts -> "Looked up via Open Food Facts"
        LookupSource.OpenProductsFacts -> "Looked up via Open Products Facts"
        LookupSource.UpcItemDb -> "Looked up via UPCitemdb"
        LookupSource.LocalDatabase -> "Matched local Basil item"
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

/**
 * Deleting takes the whole product out of Grocy, so it asks first. It slides up like the
 * Do Not Buy warning: Cancel is the easy way out, Delete is in the warning colour.
 */
@Composable
private fun DeleteProductPrompt(
    productName: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val warning = MaterialTheme.colorScheme.error
    PromptDialog(
        onDismissRequest = onCancel,
        padding = 20.dp,
        highlight = warning,
        top = {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = warning,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Delete $productName?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This removes the product and all its stock from Grocy. It can't be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        bottom = { sideBySide ->
            if (!sideBySide) Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("delete_cancel_button"),
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = warning,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("delete_confirm_button"),
                ) { Text(stringResource(R.string.delete_action)) }
            }
        },
    )
}

/**
 * The product's picture in the Edit sheet, with a camera badge: tap to take a new one or
 * choose one from the phone's photos. [localPhoto] is one just added, shown while it goes
 * up; without any picture, it asks for one.
 */
@Composable
private fun ProductPhotoTile(
    imageUrl: String?,
    localPhoto: String?,
    name: String,
    // Null (with no product to add to) leaves the picture as it is
    onTakePhoto: (() -> Unit)?,
    onChoosePhoto: () -> Unit,
) {
    val model: Any? = localPhoto?.let { java.io.File(it) } ?: imageUrl?.takeIf { it.isNotBlank() }
    var choosing by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(76.dp)
            .then(
                if (onTakePhoto != null) {
                    Modifier.clickable(onClickLabel = "Add a photo of $name", onClick = { choosing = true })
                } else {
                    Modifier
                },
            )
            .testTag("edit_photo"),
    ) {
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            DropdownMenuItem(
                text = { Text("Take photo") },
                leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                onClick = {
                    choosing = false
                    onTakePhoto?.invoke()
                },
                modifier = Modifier.testTag("edit_photo_camera"),
            )
            DropdownMenuItem(
                text = { Text("Choose from gallery") },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                onClick = {
                    choosing = false
                    onChoosePhoto()
                },
                modifier = Modifier.testTag("edit_photo_gallery"),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (model != null) {
                SubcomposeAsyncImage(
                    model = model,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                    if (onTakePhoto != null) {
                        Text("Add photo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (model != null && onTakePhoto != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 6.dp, y = 6.dp)
                    .size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * The product's due date rules, as Grocy keeps them on the product: how many days a
 * purchase keeps (or never due), how opening, freezing and thawing change that, whether
 * the date is best before or a use-by, and whether it shouldn't be frozen. An empty
 * days field leaves that rule off.
 */
@Composable
private fun DueRulesEditor(rules: ProductDueRules, onChange: (ProductDueRules) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Due dates", style = MaterialTheme.typography.titleMedium)
        ChoiceChips(
            options = listOf(ChoiceChip(false, "Best before"), ChoiceChip(true, "Expires")),
            selected = rules.expires,
            onSelect = { onChange(rules.copy(expires = it)) },
            testTagPrefix = "edit_due_type",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DueDaysField(
                label = "Due after",
                days = if (rules.neverDue) 0 else rules.days,
                enabled = !rules.neverDue,
                onChange = { onChange(rules.copy(days = it)) },
                testTag = "edit_due_days",
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Never due", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = rules.neverDue,
                    onCheckedChange = { never -> onChange(rules.copy(days = if (never) ProductDueRules.NEVER else 0)) },
                    modifier = Modifier.testTag("edit_never_due"),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DueDaysField(
                label = "After opening",
                days = rules.daysAfterOpen,
                onChange = { onChange(rules.copy(daysAfterOpen = it)) },
                testTag = "edit_due_open",
                modifier = Modifier.weight(1f),
            )
            DueDaysField(
                label = "After freezing",
                days = rules.daysAfterFreezing,
                onChange = { onChange(rules.copy(daysAfterFreezing = it)) },
                testTag = "edit_due_freezing",
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DueDaysField(
                label = "After thawing",
                days = rules.daysAfterThawing,
                onChange = { onChange(rules.copy(daysAfterThawing = it)) },
                testTag = "edit_due_thawing",
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Don't freeze", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = rules.doNotFreeze,
                    onCheckedChange = { onChange(rules.copy(doNotFreeze = it)) },
                    modifier = Modifier.testTag("edit_do_not_freeze"),
                )
            }
        }
    }
}

/** A number of days; empty is 0, which leaves the rule off. */
@Composable
private fun DueDaysField(
    label: String,
    days: Int,
    onChange: (Int) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = if (days > 0) days.toString() else "",
        onValueChange = { text -> onChange(text.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) },
        label = { Text(label) },
        placeholder = { Text("Off") },
        suffix = { Text("days") },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.testTag(testTag),
    )
}
