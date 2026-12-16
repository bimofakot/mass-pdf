package com.massbim.masspdf.data.files

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class PdfFileScanner(
    private val context: Context,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) {

    suspend fun scanDevicePdfs(): List<PdfDocumentItem> = withContext(dispatchers.io) {
        val results = LinkedHashMap<String, PdfDocumentItem>()
        val seenPaths = HashSet<String>()
        val volumeRoots = discoverStorageVolumeRoots()

        scanMediaStorePdfs(volumeRoots, seenPaths, results)

        val visitedDirs = HashSet<String>()
        for (volume in volumeRoots) {
            if (!volume.root.exists() || !volume.root.canRead()) continue
            walkVolumeForPdfs(
                dir = volume.root,
                isRemovableVolume = volume.isRemovable,
                depth = 0,
                visitedDirs = visitedDirs,
                seenPaths = seenPaths,
                results = results
            )
        }

        appendAppSavedPdfs(seenPaths, results)

        results.values.sortedByDescending { it.lastModifiedMs }
    }

    private suspend fun scanMediaStorePdfs(
        volumeRoots: List<VolumeRoot>,
        seenPaths: MutableSet<String>,
        results: MutableMap<String, PdfDocumentItem>
    ) {
        val appCacheCanonical = runCatching { context.cacheDir.canonicalPath.lowercase(Locale.ROOT) }.getOrNull()
        val extCacheCanonical = runCatching {
            context.externalCacheDir?.canonicalPath?.lowercase(Locale.ROOT)
        }.getOrNull()

        try {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = buildMediaStoreProjection()
            val selection = "(${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR " +
                "LOWER(${MediaStore.Files.FileColumns.DISPLAY_NAME}) LIKE ?)"
            val selectionArgs = arrayOf("application/pdf", "%.pdf")
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                readMediaStoreCursor(
                    cursor = cursor,
                    collection = collection,
                    volumeRoots = volumeRoots,
                    appCacheCanonical = appCacheCanonical,
                    extCacheCanonical = extCacheCanonical,
                    seenPaths = seenPaths,
                    results = results
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun buildMediaStoreProjection(): Array<String> = buildList {
        add(MediaStore.Files.FileColumns._ID)
        add(MediaStore.Files.FileColumns.DISPLAY_NAME)
        add(MediaStore.Files.FileColumns.SIZE)
        add(MediaStore.Files.FileColumns.DATE_MODIFIED)
        add(MediaStore.Files.FileColumns.MIME_TYPE)
        @Suppress("DEPRECATION")
        add(MediaStore.Files.FileColumns.DATA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Files.FileColumns.RELATIVE_PATH)
        }
    }.toTypedArray()

    private suspend fun readMediaStoreCursor(
        cursor: android.database.Cursor,
        collection: Uri,
        volumeRoots: List<VolumeRoot>,
        appCacheCanonical: String?,
        extCacheCanonical: String?,
        seenPaths: MutableSet<String>,
        results: MutableMap<String, PdfDocumentItem>
    ) {
        val cols = MediaStoreColumns(
            idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID),
            nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME),
            sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE),
            dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED),
            dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA),
            relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
            } else {
                -1
            }
        )

        while (cursor.moveToNext()) {
            currentCoroutineContext().ensureActive()
            readMediaStoreRow(
                cursor = cursor,
                cols = cols,
                collection = collection,
                volumeRoots = volumeRoots,
                excludedPrefixes = listOfNotNull(appCacheCanonical, extCacheCanonical),
                seenPaths = seenPaths,
                results = results
            )
        }
    }

    private fun readMediaStoreRow(
        cursor: android.database.Cursor,
        cols: MediaStoreColumns,
        collection: Uri,
        volumeRoots: List<VolumeRoot>,
        excludedPrefixes: List<String>,
        seenPaths: MutableSet<String>,
        results: MutableMap<String, PdfDocumentItem>
    ) {
        val name = cursor.getString(cols.nameCol) ?: return
        val size = cursor.getLong(cols.sizeCol)
        if (size <= 0L) return

        val rawPath = if (cols.dataCol >= 0) cursor.getString(cols.dataCol) else null
        val lowerRawPath = rawPath?.replace('\\', '/')?.lowercase(Locale.ROOT)
        if (lowerRawPath != null && isExcludedInternalOrRestrictedPath(lowerRawPath, excludedPrefixes)) {
            return
        }

        val rawFile = rawPath?.let { File(it) }
        if (rawFile != null && !rawFile.exists() && rawFile.parentFile?.canRead() == true) {
            return
        }

        val id = cursor.getLong(cols.idCol)
        val modifiedSec = cursor.getLong(cols.dateCol)
        val relPath = if (cols.relPathCol >= 0) cursor.getString(cols.relPathCol).orEmpty() else ""
        val validLocalPath = rawFile?.takeIf { f -> f.exists() && f.isFile }?.absolutePath
        val pathForLabel = validLocalPath ?: "$relPath$name"
        val isRemovable = validLocalPath?.let { p ->
            volumeRoots.any { it.isRemovable && p.startsWith(it.root.absolutePath) }
        } ?: false

        val docKey = "media_$id"
        results[docKey] = PdfDocumentItem(
            docKey = docKey,
            title = name,
            uriString = ContentUris.withAppendedId(collection, id).toString(),
            localPath = validLocalPath ?: rawPath,
            sizeBytes = size,
            lastModifiedMs = modifiedSec * 1000L,
            folderLabel = classifyFolderLabel(pathForLabel, isRemovable)
        )

        recordSeenMediaStorePaths(validLocalPath ?: rawPath, relPath, name, volumeRoots, seenPaths)
    }

    private data class MediaStoreColumns(
        val idCol: Int,
        val nameCol: Int,
        val sizeCol: Int,
        val dateCol: Int,
        val dataCol: Int,
        val relPathCol: Int
    )

    private fun recordSeenMediaStorePaths(
        localOrRawPath: String?,
        relPath: String,
        name: String,
        volumeRoots: List<VolumeRoot>,
        seenPaths: MutableSet<String>
    ) {
        localOrRawPath?.let { seenPaths.add(normalizePathKey(it)) }
        if (relPath.isNotBlank()) {
            val primaryRoot = volumeRoots.firstOrNull { !it.isRemovable }?.root
            if (primaryRoot != null) {
                seenPaths.add(normalizePathKey(File(primaryRoot, "$relPath$name").absolutePath))
            }
        }
    }

    private fun appendAppSavedPdfs(seenPaths: MutableSet<String>, results: MutableMap<String, PdfDocumentItem>) {
        val savedDir = File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME)
        if (!savedDir.exists()) return
        savedDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".pdf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.forEach { file ->
                val canonical = normalizePathKey(file.absolutePath)
                if (seenPaths.add(canonical)) {
                    val docKey = "saved_${file.name}"
                    val displayName = file.name.substringAfter("__", file.name)
                    results[docKey] = PdfDocumentItem(
                        docKey = docKey,
                        title = displayName,
                        uriString = Uri.fromFile(file).toString(),
                        localPath = file.absolutePath,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified(),
                        folderLabel = IntentPdfImporter.FOLDER_SAVED
                    )
                }
            }
    }

    private suspend fun walkVolumeForPdfs(
        dir: File,
        isRemovableVolume: Boolean,
        depth: Int,
        visitedDirs: MutableSet<String>,
        seenPaths: MutableSet<String>,
        results: MutableMap<String, PdfDocumentItem>
    ) {
        currentCoroutineContext().ensureActive()
        if (depth > MAX_WALK_DEPTH) return
        val canonicalDir = runCatching { dir.canonicalPath }.getOrNull() ?: return
        if (!visitedDirs.add(canonicalDir)) return

        val children = dir.listFiles() ?: return
        for (child in children) {
            currentCoroutineContext().ensureActive()
            val childName = child.name
            if (childName.endsWith(".pdf", ignoreCase = true)) {
                addScannedFileIfNew(child, childName, isRemovableVolume, seenPaths, results)
            } else if (child.isDirectory && !shouldSkipDirectory(childName, child.absolutePath, depth)) {
                walkVolumeForPdfs(
                    dir = child,
                    isRemovableVolume = isRemovableVolume,
                    depth = depth + 1,
                    visitedDirs = visitedDirs,
                    seenPaths = seenPaths,
                    results = results
                )
            }
        }
    }

    private fun addScannedFileIfNew(
        file: File,
        fileName: String,
        isRemovableVolume: Boolean,
        seenPaths: MutableSet<String>,
        results: MutableMap<String, PdfDocumentItem>
    ) {
        if (!file.isFile || file.length() <= 0L) return
        val canonicalFile = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val pathKey = normalizePathKey(canonicalFile)
        if (!seenPaths.add(pathKey)) return

        val docKey = "file_${IntentPdfImporter.shortSha256(pathKey)}"
        results[docKey] = PdfDocumentItem(
            docKey = docKey,
            title = fileName,
            uriString = Uri.fromFile(file).toString(),
            localPath = canonicalFile,
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified(),
            folderLabel = classifyFolderLabel(canonicalFile, isRemovableVolume)
        )
    }

    private fun isExcludedInternalOrRestrictedPath(
        normalizedLowerPath: String,
        excludedPrefixes: List<String>
    ): Boolean {
        if (normalizedLowerPath.contains("/android/data/") || normalizedLowerPath.contains("/android/obb/")) {
            return true
        }
        return excludedPrefixes.any { normalizedLowerPath.startsWith(it) }
    }

    private fun discoverStorageVolumeRoots(): List<VolumeRoot> {
        val roots = LinkedHashMap<String, VolumeRoot>()

        try {
            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val volumes = storageManager?.storageVolumes.orEmpty()
            for (vol in volumes) {
                val dir: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vol.directory
                } else {
                    if (vol.isPrimary) Environment.getExternalStorageDirectory() else null
                }
                if (dir != null && dir.exists()) {
                    roots[normalizePathKey(dir.absolutePath)] = VolumeRoot(dir, vol.isRemovable)
                }
            }
        } catch (_: Exception) {
        }

        try {
            val pkgSegment = "/Android/data/${context.packageName}"
            context.getExternalFilesDirs(null).filterNotNull().forEachIndexed { index, appDir ->
                val volumePath = appDir.absolutePath.substringBefore(pkgSegment, "")
                if (volumePath.isNotBlank()) {
                    val rootDir = File(volumePath)
                    if (rootDir.exists()) {
                        roots.putIfAbsent(
                            normalizePathKey(rootDir.absolutePath),
                            VolumeRoot(rootDir, isRemovable = index > 0)
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        @Suppress("DEPRECATION")
        val primary = Environment.getExternalStorageDirectory()
        if (primary != null && primary.exists()) {
            roots.putIfAbsent(normalizePathKey(primary.absolutePath), VolumeRoot(primary, isRemovable = false))
        }

        return roots.values.toList()
    }

    private fun normalizePathKey(path: String): String = runCatching { File(path).canonicalPath.lowercase(Locale.ROOT) }
        .getOrDefault(path.lowercase(Locale.ROOT))

    fun resolvePickedUri(uri: Uri): PdfDocumentItem? = try {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        var displayName = "Dokumen.pdf"
        var sizeBytes = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    displayName = cursor.getString(nameIdx) ?: displayName
                }
                if (sizeIdx >= 0) {
                    sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
        if (sizeBytes <= 0L) {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) sizeBytes = afd.length
            }
        }
        PdfDocumentItem(
            docKey = "uri_${IntentPdfImporter.shortSha256(uri.toString())}",
            title = displayName,
            uriString = uri.toString(),
            localPath = null,
            sizeBytes = sizeBytes,
            lastModifiedMs = System.currentTimeMillis(),
            folderLabel = "Dipilih"
        )
    } catch (_: Exception) {
        null
    }

    private data class VolumeRoot(val root: File, val isRemovable: Boolean)

    companion object {
        private const val MAX_WALK_DEPTH = 12

        private val TOP_LEVEL_NON_PDF_DIRS = setOf(
            "dcim",
            "pictures",
            "movies",
            "music",
            "alarms",
            "notifications",
            "ringtones",
            "podcasts",
            "audiobooks",
            "recordings"
        )

        private val MESSENGER_MEDIA_ONLY_DIRS = setOf(
            "whatsapp images",
            "whatsapp video",
            "whatsapp audio",
            "whatsapp voice notes",
            "whatsapp animated gifs",
            "whatsapp stickers",
            "whatsapp profile photos",
            "whatsapp statuses",
            "whatsapp backups",
            "whatsapp business images",
            "whatsapp business video",
            "whatsapp business audio",
            "whatsapp business voice notes",
            "whatsapp business animated gifs",
            "whatsapp business stickers",
            "telegram images",
            "telegram video",
            "telegram audio",
            "telegram stories",
            "thumbnails"
        )

        fun shouldSkipDirectory(dirName: String, fullPath: String, depth: Int = 0): Boolean {
            if (dirName.startsWith(".")) return true
            val lowerName = dirName.lowercase(Locale.ROOT)
            if (lowerName == "lost.dir" || lowerName == "trash" || lowerName == "\$recycle.bin") {
                return true
            }
            if (depth == 0 && lowerName in TOP_LEVEL_NON_PDF_DIRS) {
                return true
            }
            if (lowerName in MESSENGER_MEDIA_ONLY_DIRS) {
                return true
            }
            val normalized = fullPath.replace('\\', '/').lowercase(Locale.ROOT)
            return normalized.endsWith("/android/data") || normalized.endsWith("/android/obb")
        }

        fun classifyFolderLabel(path: String, isRemovableVolume: Boolean = false): String {
            val normalized = path.replace('\\', '/')
            val lower = normalized.lowercase(Locale.ROOT)
            return when {
                lower.contains("whatsapp") -> "WhatsApp"
                lower.contains("telegram") -> "Telegram"
                lower.contains("/download/") ||
                    lower.endsWith("/download") ||
                    lower.contains("/downloads/") -> "Unduhan"
                lower.contains("/documents/") || lower.endsWith("/documents") -> "Dokumen"
                isRemovableVolume -> "SD Card"
                else -> {
                    val parentName = File(normalized).parentFile?.name?.trim().orEmpty()
                    if (parentName.isNotBlank() && parentName != "0" && parentName != "emulated") {
                        parentName
                    } else {
                        "Penyimpanan"
                    }
                }
            }
        }
    }
}
