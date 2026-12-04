package com.skar.photocatalogs

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

sealed interface Screen {
    data object Camera : Screen
    data object Catalogs : Screen
    data class Photos(val catalog: String) : Screen
    data class Viewer(val catalog: String, val startIndex: Int) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CatalogStore(app)

    var catalogs by mutableStateOf(store.load())
        private set

    var selected by mutableStateOf(store.selected?.takeIf { it in catalogs } ?: catalogs.firstOrNull())
        private set

    var screen by mutableStateOf<Screen>(Screen.Camera)

    /** Bumped whenever photos are added or deleted so lists/counts reload. */
    var photosVersion by mutableIntStateOf(0)
        private set

    fun photosChanged() {
        photosVersion++
    }

    fun select(name: String) {
        selected = name
        store.selected = name
    }

    /** Returns an error message, or null on success. An existing name (any case) is just selected. */
    fun addCatalog(raw: String): String? {
        val name = sanitizeFolderName(raw)
        if (name.isEmpty()) return "Please enter a name"
        val existing = catalogs.firstOrNull { it.equals(name, ignoreCase = true) }
        if (existing != null) {
            select(existing)
            return null
        }
        catalogs = catalogs + name
        store.save(catalogs)
        select(name)
        return null
    }

    /** Removes the catalog from the app only; photos stay in DCIM. */
    fun removeCatalog(name: String) {
        catalogs = catalogs - name
        store.save(catalogs)
        if (selected == name) {
            selected = catalogs.firstOrNull()
            store.selected = selected
        }
    }

    fun back(): Boolean {
        screen = when (val s = screen) {
            Screen.Camera -> return false
            Screen.Catalogs -> Screen.Camera
            is Screen.Photos -> Screen.Camera
            is Screen.Viewer -> Screen.Photos(s.catalog)
        }
        return true
    }
}
