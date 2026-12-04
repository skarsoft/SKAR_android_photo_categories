package com.skar.photocatalogs

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val flashModes = listOf(
    ImageCapture.FLASH_MODE_OFF to "Flash off",
    ImageCapture.FLASH_MODE_AUTO to "Flash auto",
    ImageCapture.FLASH_MODE_ON to "Flash on",
)

@Composable
fun CameraScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var flashIndex by rememberSaveable { mutableIntStateOf(0) }
    val shutterFlash = remember { Animatable(0f) }
    var macroOn by rememberSaveable { mutableStateOf(false) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    DisposableEffect(lifecycleOwner, hasPermission) {
        if (hasPermission) controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    controller.imageCaptureFlashMode = flashModes[flashIndex].first

    val macroSupport by produceState<MacroSupport?>(null, hasPermission) {
        if (hasPermission) value = runCatching { detectMacroSupport(context) }.getOrNull()
    }

    fun applyMacro() {
        val support = macroSupport ?: return
        val useCloseCamera = macroOn && support.closeFocusCamera != null
        val selector = if (useCloseCamera) support.closeFocusCamera!! else CameraSelector.DEFAULT_BACK_CAMERA
        if (controller.cameraSelector != selector) controller.cameraSelector = selector
        controller.setZoomRatio(if (macroOn && !useCloseCamera) MACRO_FALLBACK_ZOOM else 1f)
    }
    LaunchedEffect(macroOn, macroSupport) {
        if (hasPermission) controller.initializationFuture.addListener(::applyMacro, ContextCompat.getMainExecutor(context))
    }
    // The camera closes when the app goes to the background; restore macro zoom when it comes back.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) applyMacro() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun toggleMacro() {
        macroOn = !macroOn
        val support = macroSupport
        val msg = when {
            !macroOn -> "Macro off"
            support?.closeFocusCamera != null -> "Macro: using close-up camera"
            else -> "Macro: 2× zoom. Hold phone ~15 cm away, tap item to focus." +
                " (This phone shares ${support?.backCameraCount ?: 0} back camera(s) with apps, none closer-focusing.)"
        }
        Toast.makeText(context, msg, if (macroOn) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    val selected = vm.selected
    val photos by produceState<List<android.net.Uri>>(emptyList(), selected, vm.photosVersion) {
        value = if (selected == null) emptyList() else withContext(Dispatchers.IO) { Photos.list(context, selected) }
    }

    fun takePhoto() {
        val catalog = vm.selected ?: return
        scope.launch {
            shutterFlash.snapTo(0.7f)
            shutterFlash.animateTo(0f, tween(180))
        }
        controller.takePicture(
            Photos.outputOptions(context, catalog),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = vm.photosChanged()
                override fun onError(e: ImageCaptureException) {
                    Toast.makeText(context, "Could not save photo: ${e.message}", Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding(),
    ) {
        CatalogBar(
            catalogs = vm.catalogs,
            selected = selected,
            onSelect = vm::select,
            onAdd = { showAddDialog = true },
            onOpenList = { vm.screen = Screen.Catalogs },
        )

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (hasPermission) {
                AndroidView(
                    factory = {
                        PreviewView(it).apply {
                            scaleType = PreviewView.ScaleType.FIT_CENTER
                            this.controller = controller
                        }
                    },
                    // Photos are 4:3, so the preview shows exactly what gets saved.
                    modifier = Modifier.aspectRatio(3f / 4f),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .alpha(shutterFlash.value)
                        .background(Color.White),
                )
                if (selected == null) {
                    Column(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Create a catalog to start", color = Color.White, fontSize = 18.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showAddDialog = true }) { Text("New catalog") }
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Camera permission is needed to take photos", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Allow camera")
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LastPhotoThumb(
                last = photos.firstOrNull(),
                count = photos.size,
                onClick = { selected?.let { vm.screen = Screen.Photos(it) } },
            )
            ShutterButton(enabled = hasPermission && selected != null, onClick = ::takePhoto)
            Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { flashIndex = (flashIndex + 1) % flashModes.size }) {
                    Text(flashModes[flashIndex].second, color = Color.White, fontSize = 12.sp)
                }
                TextButton(
                    onClick = ::toggleMacro,
                    enabled = hasPermission,
                    modifier = Modifier.background(
                        if (macroOn) MaterialTheme.colorScheme.secondary else Color.Transparent,
                        RoundedCornerShape(50),
                    ),
                ) {
                    Text(
                        if (macroOn) "Macro on" else "Macro",
                        color = if (macroOn) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (macroOn) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddCatalogDialog(onDismiss = { showAddDialog = false }, onAdd = vm::addCatalog)
    }
}

@Composable
private fun CatalogBar(
    catalogs: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onOpenList: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selected, catalogs) {
        val i = catalogs.indexOf(selected)
        if (i >= 0) listState.animateScrollToItem(i)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onOpenList) {
            Icon(Icons.Default.Menu, contentDescription = "All catalogs", tint = Color.White)
        }
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(catalogs, key = { it }) { name ->
                FilterChip(
                    selected = name == selected,
                    onClick = { onSelect(name) },
                    label = {
                        Text(
                            name,
                            fontSize = 16.sp,
                            fontWeight = if (name == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.Black,
                    ),
                )
            }
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Default.Add, contentDescription = "New catalog", tint = Color.White)
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(80.dp)
            .border(4.dp, if (enabled) Color.White else Color.Gray, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.DarkGray)
            .clickable(enabled = enabled, onClick = onClick),
    )
}

@Composable
private fun LastPhotoThumb(last: android.net.Uri?, count: Int, onClick: () -> Unit) {
    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.DarkGray)
                .clickable(onClick = onClick),
        ) {
            if (last != null) {
                AsyncImage(
                    model = last,
                    contentDescription = "Photos in this catalog",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (count > 0) {
            Text(
                count.toString(),
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
fun AddCatalogDialog(onDismiss: () -> Unit, onAdd: (String) -> String?) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun submit() {
        error = onAdd(text)
        if (error == null) onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New catalog") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    singleLine = true,
                    label = { Text("Name") },
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "Saved to DCIM/${sanitizeFolderName(text).ifEmpty { "…" }}")
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.focusRequester(focus),
                )
            }
        },
        confirmButton = { TextButton(onClick = ::submit) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
