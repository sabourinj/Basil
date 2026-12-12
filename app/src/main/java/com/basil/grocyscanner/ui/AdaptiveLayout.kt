package com.basil.grocyscanner.ui

import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.navigationBarsPadding
import android.content.Context
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.data.SecurePrefs

/**
 * How much room Basil has on screen, from the window size (not the orientation alone,
 * so split-screen and tablets in portrait get the right one too).
 *
 * @property twoPane wide enough to show a result as two halves side by side
 * @property compactHeight short enough that the top and bottom bars should slim down
 */
@Immutable
data class ScreenLayout(val twoPane: Boolean, val compactHeight: Boolean) {
    /**
     * Two panes with height to spare (tablets, the Pi panel): bigger picture, text and
     * buttons. The Pi draws at density 120, so normal dp sizes look small there.
     */
    val roomy: Boolean get() = twoPane && !compactHeight

    companion object {
        /** Any window this wide splits, portrait or not (a 10" tablet held upright). */
        val EXPANDED_WIDTH = 840.dp
        /** A landscape window at least this wide splits (phones on their side, a 7" panel). */
        val TWO_PANE_MIN_WIDTH = 520.dp
        /** Below this height the bars get thinner, to leave room for the result. */
        val COMPACT_HEIGHT = 480.dp

        val Phone = ScreenLayout(twoPane = false, compactHeight = false)

        fun forSize(width: Dp, height: Dp) = ScreenLayout(
            twoPane = width >= EXPANDED_WIDTH || (width >= TWO_PANE_MIN_WIDTH && width > height),
            compactHeight = height < COMPACT_HEIGHT
        )
    }
}

/** The layout for the current window. Also works inside dialogs and previews. */
@Composable
fun rememberScreenLayout(): ScreenLayout {
    val config = LocalConfiguration.current
    return ScreenLayout.forSize(config.screenWidthDp.dp, config.screenHeightDp.dp)
}

/**
 * Two halves side by side, each centered. A pane that doesn't fit scrolls; pass
 * `endScrolls = false` when the end pane manages its own scrolling list.
 * Each pane gets its height, e.g. to size a picture to fit.
 */
@Composable
fun TwoPane(
    modifier: Modifier = Modifier,
    startScrolls: Boolean = true,
    endScrolls: Boolean = true,
    start: @Composable ColumnScope.(paneHeight: Dp) -> Unit,
    end: @Composable ColumnScope.(paneHeight: Dp) -> Unit
) {
    Row(modifier = modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Pane(Modifier.weight(1f), startScrolls, start)
        Pane(Modifier.weight(1f), endScrolls, end)
    }
}

@Composable
private fun Pane(modifier: Modifier, scrolls: Boolean, content: @Composable ColumnScope.(Dp) -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val paneHeight = maxHeight
        Column(
            modifier = if (scrolls) {
                // At least the pane's height, so short content still sits in the middle
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = paneHeight)
            } else {
                Modifier.fillMaxSize()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) { content(paneHeight) }
    }
}

/**
 * A prompt pop-up (expiration date, quantity). Normally one column: [top] then [bottom].
 * On a short landscape screen, where that would push Save off the bottom, [top] (the
 * picker) and [bottom] (the shortcuts and buttons) sit side by side instead; both are
 * told which, so dividers between them can be left out.
 *
 * Styled like Basil's other sheets and dialogs. [highlight], when set, colours the sheet's
 * handle (or the dialog's edge), as the date prompt does to flash a scan it can't use.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptDialog(
    onDismissRequest: () -> Unit,
    padding: Dp,
    highlight: Color? = null,
    top: @Composable ColumnScope.(sideBySide: Boolean) -> Unit,
    bottom: @Composable ColumnScope.(sideBySide: Boolean) -> Unit
) {
    val config = LocalConfiguration.current
    val sideBySide = config.screenHeightDp.dp < ScreenLayout.COMPACT_HEIGHT &&
        config.screenWidthDp.dp >= ScreenLayout.TWO_PANE_MIN_WIDTH
    if (!sideBySide) {
        // Slides up from the bottom, like the item sheets
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = Modifier.sheetBelowHeader(),
            containerColor = SheetPurple,
            scrimColor = SheetScrim,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = {
                if (highlight != null) {
                    BottomSheetDefaults.DragHandle(color = highlight)
                } else {
                    BottomSheetDefaults.DragHandle()
                }
            }
        ) {
            ForwardScannerKeys()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                top(false)
                bottom(false)
            }
        }
    } else {
        Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                shape = AlertDialogDefaults.shape,
                color = AlertDialogDefaults.containerColor,
                tonalElevation = AlertDialogDefaults.TonalElevation,
                border = highlight?.let { BorderStroke(2.dp, it) },
                modifier = Modifier.widthIn(max = 680.dp).padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(padding),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { top(true) }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { bottom(true) }
                }
            }
        }
    }
}

/**
 * For bottom sheets: their top edge stops just below Basil's header, however tall their
 * content, so the header (and the status bar and camera cutout above it) stays in view.
 */
@Composable
fun Modifier.sheetBelowHeader(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
        .padding(top = com.basil.grocyscanner.ui.components.BasilHeaderHeight + 4.dp)

/** Where Grocy serves a product's picture, or null when it has none. */
fun productImageUrl(context: Context, pictureName: String?): String? {
    if (pictureName.isNullOrEmpty()) return null
    val rawUrl = SecurePrefs.get(context).getString("API_URL", "") ?: ""
    var safeUrl = if (rawUrl.endsWith("/")) rawUrl else "$rawUrl/"
    if (!safeUrl.endsWith("api/")) safeUrl += "api/"
    val encodedName = Base64.encodeToString(pictureName.toByteArray(), Base64.NO_WRAP)
    return "${safeUrl}files/productpictures/$encodedName"
}

/**
 * The product's picture from Grocy. Products without one get a plain box icon when
 * [placeholder] is set, so a two-pane layout keeps its balance; otherwise nothing.
 */
@Composable
fun ProductImage(product: ProductDetails, size: Dp, placeholder: Boolean = false) {
    val context = LocalContext.current
    // Previews have no encrypted prefs to read the server from
    val imageUrl = if (LocalInspectionMode.current) null else productImageUrl(context, product.picture_file_name)
    val shape = RoundedCornerShape(12.dp)
    if (imageUrl != null) {
        val apiToken = SecurePrefs.get(context).getString("API_TOKEN", "") ?: ""
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .addHeader("GROCY-API-KEY", apiToken)
                .crossfade(true)
                .build(),
            contentDescription = "Product Image",
            modifier = Modifier.size(size).clip(shape)
        )
    } else if (placeholder) {
        Box(
            modifier = Modifier.size(size).clip(shape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Inventory2,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}
