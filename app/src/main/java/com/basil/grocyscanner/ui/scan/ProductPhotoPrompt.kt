package com.basil.grocyscanner.ui.scan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.basil.grocyscanner.ui.PromptDialog
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.rememberCameraPermission
import com.basil.grocyscanner.viewmodel.PhotoPrompt
import com.basil.grocyscanner.work.ProductPictureWorker
import java.io.File

/**
 * Asks for a photo of a product a scan just created when its source had no picture. The
 * phone's camera app takes it; the background queue shrinks it and puts it on the
 * product in Grocy, so the next scan doesn't wait.
 */
@Composable
fun ProductPhotoPrompt(
    prompt: PhotoPrompt,
    onPhotoTaken: (PhotoPrompt, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentPrompt by rememberUpdatedState(prompt)
    val withCamera = rememberProductPhotoCapture(
        productId = prompt.productId,
        productName = prompt.productName,
        onPhotoTaken = { path -> onPhotoTaken(currentPrompt, path) },
    )
    val fromGallery = rememberProductPhotoPick(
        productId = prompt.productId,
        productName = prompt.productName,
        onPhotoTaken = { path -> onPhotoTaken(currentPrompt, path) },
    )

    PromptDialog(
        onDismissRequest = onDismiss,
        padding = 20.dp,
        top = {
            Icon(
                Icons.Default.PhotoCamera,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Add a picture?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${prompt.productName} is new, and no source had a picture of it. Take one or choose one, and Basil adds it in Grocy.",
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
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("photo_prompt_skip"),
                ) { Text("Skip") }
                Button(
                    onClick = withCamera,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("photo_prompt_take"),
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Take photo")
                }
            }
            TextButton(
                onClick = fromGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("photo_prompt_gallery"),
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Choose from gallery")
            }
        },
    )
}

/**
 * Takes a photo of [productId] with the phone's camera app, asking for the camera first if
 * need be. [onPhotoTaken] gets the JPEG's path, in the folder the picture queue reads from;
 * call the returned function to start.
 */
@Composable
fun rememberProductPhotoCapture(
    productId: Int,
    productName: String,
    onPhotoTaken: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val currentId by rememberUpdatedState(productId)
    val currentName by rememberUpdatedState(productName)
    val currentOnTaken by rememberUpdatedState(onPhotoTaken)
    // The file the camera app is writing to; kept across the trip out to the camera app
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val path = pendingPath ?: return@rememberLauncherForActivityResult
        pendingPath = null
        val file = File(path)
        if (saved && file.length() > 0) {
            currentOnTaken(path)
            showMessage("Adding the photo to $currentName", false)
        } else {
            file.delete()
        }
    }
    val launchCamera = remember(context) {
        {
            val file = File(ProductPictureWorker.photoDir(context), "$currentId-${System.currentTimeMillis()}.jpg")
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
            pendingPath = file.path
            try {
                takePicture.launch(uri)
            } catch (e: android.content.ActivityNotFoundException) {
                pendingPath = null
                showMessage("No camera app to take the photo", true)
            }
        }
    }
    // The phone's camera app needs Basil's camera permission too, since Basil asks for it
    return rememberCameraPermission(onGranted = { launchCamera() })
}

/**
 * Picks a picture of [productId] from the phone's photos (Android's photo picker, which needs
 * no permission). [onPhotoTaken] gets a copy's path in the folder the picture queue reads
 * from, which shrinks it and turns it upright as it does a camera photo; call the returned
 * function to start.
 */
@Composable
fun rememberProductPhotoPick(
    productId: Int,
    productName: String,
    onPhotoTaken: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val scope = rememberCoroutineScope()
    val currentId by rememberUpdatedState(productId)
    val currentName by rememberUpdatedState(productName)
    val currentOnTaken by rememberUpdatedState(onPhotoTaken)

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val file = File(ProductPictureWorker.photoDir(context), "$currentId-${System.currentTimeMillis()}.jpg")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    file.path.takeIf { file.length() > 0 }
                }.getOrNull() ?: run {
                    file.delete()
                    null
                }
            }
            if (path != null) {
                currentOnTaken(path)
                showMessage("Adding the photo to $currentName", false)
            } else {
                showMessage("Couldn't read that picture", true)
            }
        }
    }
    return remember(pick) {
        {
            try {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (e: android.content.ActivityNotFoundException) {
                showMessage("No gallery to choose a picture from", true)
            }
        }
    }
}
