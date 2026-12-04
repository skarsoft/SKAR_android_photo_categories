package com.skar.photocatalogs

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberPhotos(vm: AppViewModel, catalog: String): List<Uri>? {
    val context = LocalContext.current
    val photos by produceState<List<Uri>?>(null, catalog, vm.photosVersion) {
        value = withContext(Dispatchers.IO) { Photos.list(context, catalog) }
    }
    return photos
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<String?>(null) }
    val counts by produceState(emptyMap<String, Int>(), vm.catalogs, vm.photosVersion) {
        value = withContext(Dispatchers.IO) { vm.catalogs.associateWith { Photos.list(context, it).size } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Catalogs") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Default.Add, contentDescription = "New catalog")
            }
        },
    ) { padding ->
        if (vm.catalogs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No catalogs yet. Tap + to create one.")
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(vm.catalogs, key = { it }) { name ->
                ListItem(
                    headlineContent = { Text(name) },
                    supportingContent = {
                        val n = counts[name]
                        Text("${n ?: "…"} photos · DCIM/$name")
                    },
                    leadingContent = {
                        if (name == vm.selected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { vm.screen = Screen.Photos(name) }) { Text("Photos") }
                            IconButton(onClick = { toRemove = name }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove from list")
                            }
                        }
                    },
                    modifier = Modifier.clickable {
                        vm.select(name)
                        vm.screen = Screen.Camera
                    },
                )
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        AddCatalogDialog(onDismiss = { showAdd = false }, onAdd = vm::addCatalog)
    }
    toRemove?.let { name ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove \"$name\"?") },
            text = { Text("It will be removed from this app's list. The photos stay in DCIM/$name.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeCatalog(name)
                    toRemove = null
                    Toast.makeText(context, "Removed $name from list", Toast.LENGTH_SHORT).show()
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(vm: AppViewModel, catalog: String) {
    val photos = rememberPhotos(vm, catalog)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (photos == null) catalog else "$catalog (${photos.size})") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        when {
            photos == null -> Unit
            photos.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No photos in DCIM/$catalog yet")
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(padding),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(photos, key = { _, uri -> uri.toString() }) { index, uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(Color.DarkGray)
                            .clickable { vm.screen = Screen.Viewer(catalog, index) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewerScreen(vm: AppViewModel, catalog: String, startIndex: Int) {
    val context = LocalContext.current
    val photos = rememberPhotos(vm, catalog) ?: return
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { vm.screen = Screen.Photos(catalog) }
        return
    }
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
    var confirmDelete by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage, photos.size) { zoomed = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            key = { photos[it].toString() },
            // While zoomed in, one-finger drags pan the photo instead of switching photos.
            userScrollEnabled = !zoomed,
        ) { page ->
            ZoomableImage(
                uri = photos[page],
                isCurrentPage = page == pager.currentPage,
                onZoomedChange = { if (page == pager.currentPage) zoomed = it },
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .background(Color.Black.copy(alpha = 0.4f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "${pager.currentPage + 1} / ${photos.size}",
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete photo", tint = Color.White)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this photo?") },
            text = { Text("It will be permanently deleted from the phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val uri = photos.getOrNull(pager.currentPage) ?: return@TextButton
                    if (Photos.delete(context, uri)) {
                        vm.photosChanged()
                    } else {
                        Toast.makeText(context, "Could not delete photo", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
