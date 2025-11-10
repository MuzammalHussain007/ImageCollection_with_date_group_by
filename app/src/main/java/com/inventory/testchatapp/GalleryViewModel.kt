package com.inventory.testchatapp

import android.app.Application
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class ImageItem(
    val uri: Uri,
    var isSelected: Boolean = false
)

data class ImageGroup(
    val month: String, // Example: "November 2025"
    val images: List<ImageItem>,
    var isGroupSelected: Boolean = false
)


class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val _groupedImages = MutableStateFlow<List<ImageGroup>>(emptyList())
    val groupedImages: StateFlow<List<ImageGroup>> = _groupedImages

    fun loadImages() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            val imageMap = mutableMapOf<String, MutableList<ImageItem>>()

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_ADDED
            )
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault()) // 🔹 Month grouping

            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val dateAddedSeconds = cursor.getLong(dateColumn)
                    val dateAddedMillis = dateAddedSeconds * 1000L
                    val month = monthFormat.format(Date(dateAddedMillis))

                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val list = imageMap.getOrPut(month) { mutableListOf() }
                    list.add(ImageItem(uri))
                }
            }

            val grouped = imageMap
                .toSortedMap(compareByDescending { it })
                .map { (month, images) -> ImageGroup(month, images) }

            _groupedImages.value = grouped
        }
    }

    fun toggleGroupSelection(month: String, isSelected: Boolean) {
        _groupedImages.value = _groupedImages.value.map { group ->
            if (group.month == month) {
                group.copy(
                    isGroupSelected = isSelected,
                    images = group.images.map { it.copy(isSelected = isSelected) }
                )
            } else group
        }
    }

    fun toggleImageSelection(month: String, uri: Uri) {
        _groupedImages.value = _groupedImages.value.map { group ->
            if (group.month == month) {
                val updatedImages = group.images.map {
                    if (it.uri == uri) it.copy(isSelected = !it.isSelected) else it
                }
                val allSelected = updatedImages.all { it.isSelected }
                group.copy(images = updatedImages, isGroupSelected = allSelected)
            } else group
        }
    }

    fun getSelectedImages(): List<Uri> {
        return _groupedImages.value
            .flatMap { it.images.filter { image -> image.isSelected } }
            .map { it.uri }
    }
}