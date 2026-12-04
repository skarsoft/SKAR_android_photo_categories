package com.skar.photocatalogs

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Remembers the list of catalogs (in the order the user created them) and the last selected one. */
class CatalogStore(context: Context) {
    private val prefs = context.getSharedPreferences("catalogs", Context.MODE_PRIVATE)

    fun load(): List<String> {
        val json = prefs.getString(KEY_LIST, null) ?: return emptyList()
        val arr = JSONArray(json)
        return List(arr.length()) { arr.getString(it) }
    }

    fun save(list: List<String>) {
        prefs.edit().putString(KEY_LIST, JSONArray(list).toString()).apply()
    }

    var selected: String?
        get() = prefs.getString(KEY_SELECTED, null)
        set(value) = prefs.edit().putString(KEY_SELECTED, value).apply()

    private companion object {
        const val KEY_LIST = "list"
        const val KEY_SELECTED = "selected"
    }
}

/** Turns whatever the user typed into a safe folder name. Returns "" if nothing usable is left. */
fun sanitizeFolderName(raw: String): String =
    raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.', ' ')
        .take(60)

/** Photos live in DCIM/<catalog>/ and are written through MediaStore, so no storage permission is needed. */
object Photos {
    private val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    fun relativePath(catalog: String) = "${Environment.DIRECTORY_DCIM}/$catalog/"

    fun outputOptions(context: Context, catalog: String): ImageCapture.OutputFileOptions {
        val prefix = catalog.replace(' ', '_')
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_${timestamp.format(Date())}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath(catalog))
        }
        return ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ).build()
    }

    /** Newest first. Without a read permission, Android only shows us photos this app created. */
    fun list(context: Context, catalog: String): List<Uri> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val result = mutableListOf<Uri>()
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.RELATIVE_PATH} = ?",
            arrayOf(relativePath(catalog)),
            "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                result += ContentUris.withAppendedId(collection, cursor.getLong(idCol))
            }
        }
        return result
    }

    fun delete(context: Context, uri: Uri): Boolean =
        try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (e: SecurityException) {
            false
        }
}
