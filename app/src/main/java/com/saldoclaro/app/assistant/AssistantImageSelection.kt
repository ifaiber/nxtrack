package com.saldoclaro.app.assistant

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class ImageSource { CAMERA, GALLERY }

private fun Context.captureDirectory() = File(cacheDir, "assistant-images")

internal class AssistantImageSelection(
    private val context: Context,
    private val showSources: MutableState<Boolean>,
    private val imageUri: MutableState<Uri?>,
    private val captureName: MutableState<String?>,
) {
    val uri: Uri? get() = imageUri.value

    fun openSources() {
        showSources.value = true
    }

    fun clear() {
        captureName.value?.let { File(context.captureDirectory(), it).delete() }
        captureName.value = null
        imageUri.value = null
    }

    @Composable
    fun SourceSheet(onSelected: () -> Unit, onFailure: (Int) -> Unit) {
        val pickImage = rememberImagePicker(
            onSelected = { uri, capture ->
                imageUri.value = uri
                captureName.value = capture
                onSelected()
            },
            onFailure = onFailure,
            activeCapture = captureName.value,
        )
        if (showSources.value) {
            ImageSourceSheet(onClose = { showSources.value = false }) { source ->
                showSources.value = false
                pickImage(source)
            }
        }
    }
}

@Composable
internal fun rememberAssistantImageSelection(): AssistantImageSelection {
    val context = LocalContext.current
    val showSources = rememberSaveable { mutableStateOf(false) }
    val uri = rememberSaveable { mutableStateOf<Uri?>(null) }
    val captureName = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(context) { AssistantImageSelection(context, showSources, uri, captureName) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageSourceSheet(onClose: () -> Unit, onSelect: (ImageSource) -> Unit) {
    val text = uiStrings()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(text(Strings.string.assistant_image_title),
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleLarge)
            ListItem(
                headlineContent = { Text(text(Strings.string.assistant_image_camera)) },
                modifier = Modifier.clickable(role = Role.Button) { onSelect(ImageSource.CAMERA) },
            )
            ListItem(
                headlineContent = { Text(text(Strings.string.assistant_image_gallery)) },
                modifier = Modifier.clickable(role = Role.Button) { onSelect(ImageSource.GALLERY) },
            )
        }
    }
}

@Composable
private fun rememberImagePicker(
    onSelected: (Uri, String?) -> Unit,
    onFailure: (Int) -> Unit,
    activeCapture: String?,
): (ImageSource) -> Unit {
    val context = LocalContext.current
    val directory = remember(context) { context.captureDirectory() }
    var captureName by rememberSaveable { mutableStateOf<String?>(null) }

    fun uriFor(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.assistant-images", file)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSelected(uri, null)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = captureName?.let { File(directory, it) }
        captureName = null
        if (file != null) {
            if (saved) onSelected(uriFor(file), file.name) else file.delete()
        }
    }

    LaunchedEffect(directory) {
        val keep = listOfNotNull(captureName, activeCapture)
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
            directory.listFiles()?.filter { it.name !in keep && it.lastModified() < cutoff }?.forEach(File::delete)
        }
    }
    return { source ->
        if (captureName == null) when (source) {
            ImageSource.CAMERA -> try {
                directory.mkdirs()
                val file = File.createTempFile("photo-", ".jpg", directory)
                captureName = file.name
                camera.launch(uriFor(file))
            } catch (_: Exception) {
                captureName?.let { File(directory, it).delete() }
                captureName = null
                onFailure(Strings.string.assistant_image_camera_failed)
            }
            ImageSource.GALLERY -> try {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: Exception) {
                onFailure(Strings.string.assistant_image_read_failed)
            }
        }
    }
}
