package com.example.data.files

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class PdfFileScanner(private val context: Context) {

    suspend fun scanDevicePdfs(): List<PdfDocumentItem> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, PdfDocumentItem>()
        val seenPaths = HashSet<String>()
        val volumeRoots = discoverStorageVolumeRoots()
        val appCacheCanonical = runCatching { context.cacheDir.canonicalPath.lowercase() }.getOrNull()
        val extCacheCanonical = runCatching { context.externalCacheDir?.canonicalPath?.lowercase() }.getOrNull()

        // 1. Scan MediaStore.Files for all accessible PDF files (no folder exclusion)
        try {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = buildList {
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
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val modifiedSec = cursor.getLong(dateCol)

                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val lowerRawPath = rawPath?.replace('\\', '/')?.lowercase()
                    if (lowerRawPath != null && isExcludedInternalOrRestrictedPath(lowerRawPath, appCacheCanonical, extCacheCanonical)) {
                        continue
                    }

                    val rawFile = rawPath?.let { File(it) }
                    if (rawFile != null && !rawFile.exists() && rawFile.parentFile?.canRead() == true) {
                        // Stale ghost entry in MediaStore for an already-deleted file
                        continue
                    }
                    val validLocalPath = rawFile?.takeIf { f -> f.exists() && f.isFile }?.absolutePath

                    val pathForLabel = validLocalPath ?: "$relPath$name"
                    val isRemovable = validLocalPath?.let { p ->
                        volumeRoots.any { it.isRemovable && p.startsWith(it.root.absolutePath) }
                    } ?: false

                    val folderLabel = classifyFolderLabel(
                        path = pathForLabel,
                        isRemovableVolume = isRemovable
                    )

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val docKey = "media_$id"
                    val item = PdfDocumentItem(
                        docKey = docKey,
                        title = name,
                        uriString = contentUri.toString(),
                        localPath = validLocalPath ?: rawPath,
                        sizeBytes = size,
                        lastModifiedMs = modifiedSec * 1000L,
                        folderLabel = folderLabel
                    )
                    results[docKey] = item

                    val canonicalKey = (validLocalPath ?: rawPath)?.let { normalizePathKey(it) }
                    if (canonicalKey != null) {
                        seenPaths.add(canonicalKey)
                    }
                    if (relPath.isNotBlank()) {
                        val primaryRoot = volumeRoots.firstOrNull { !it.isRemovable }?.root
                        if (primaryRoot != null) {
                            val combined = File(primaryRoot, "$relPath$name").absolutePath
                            seenPaths.add(normalizePathKey(combined))
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Traverse all mounted internal & SD Card storage volumes directly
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

        // 3. Include permanent app-saved PDFs (filesDir/saved_pdfs, e.g. WhatsApp/HTTPS imports)
        val savedDir = File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME)
        if (savedDir.exists()) {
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
                            folderLabel = "Tersimpan"
                        )
                    }
                }
        }

        results.values.sortedByDescending { it.lastModifiedMs }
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
        val canonicalDir = try {
            dir.canonicalPath
        } catch (_: Exception) {
            return
        }
        if (!visitedDirs.add(canonicalDir)) return

        val children = dir.listFiles() ?: return
        for (child in children) {
            currentCoroutineContext().ensureActive()
            val childName = child.name
            if (childName.endsWith(".pdf", ignoreCase = true)) {
                if (child.isFile && child.length() > 0L) {
                    val canonicalFile = try {
                        child.canonicalPath
                    } catch (_: Exception) {
                        child.absolutePath
                    }
                    val pathKey = normalizePathKey(canonicalFile)
                    if (!seenPaths.add(pathKey)) continue

                    val docKey = "file_${IntentPdfImporter.shortSha256(pathKey)}"
                    results[docKey] = PdfDocumentItem(
                        docKey = docKey,
                        title = childName,
                        uriString = Uri.fromFile(child).toString(),
                        localPath = canonicalFile,
                        sizeBytes = child.length(),
                        lastModifiedMs = child.lastModified(),
                        folderLabel = classifyFolderLabel(canonicalFile, isRemovableVolume)
                    )
                }
            } else if (child.isDirectory) {
                if (shouldSkipDirectory(childName, child.absolutePath, depth)) continue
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

    private fun isExcludedInternalOrRestrictedPath(
        normalizedLowerPath: String,
        appCacheCanonical: String?,
        extCacheCanonical: String?
    ): Boolean {
        if (normalizedLowerPath.contains("/android/data/") || normalizedLowerPath.contains("/android/obb/")) {
            return true
        }
        if (appCacheCanonical != null && normalizedLowerPath.startsWith(appCacheCanonical)) return true
        if (extCacheCanonical != null && normalizedLowerPath.startsWith(extCacheCanonical)) return true
        return false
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
                    val key = normalizePathKey(dir.absolutePath)
                    roots[key] = VolumeRoot(dir, vol.isRemovable)
                }
            }
        } catch (_: Exception) {
        }

        // Fallback for API 26-29 removable SD cards via getExternalFilesDirs
        try {
            val pkgSegment = "/Android/data/${context.packageName}"
            context.getExternalFilesDirs(null).filterNotNull().forEachIndexed { index, appDir ->
                val abs = appDir.absolutePath
                val volumePath = abs.substringBefore(pkgSegment, "")
                if (volumePath.isNotBlank()) {
                    val rootDir = File(volumePath)
                    if (rootDir.exists()) {
                        val key = normalizePathKey(rootDir.absolutePath)
                        if (!roots.containsKey(key)) {
                            roots[key] = VolumeRoot(rootDir, isRemovable = index > 0)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        @Suppress("DEPRECATION")
        val primary = Environment.getExternalStorageDirectory()
        if (primary != null && primary.exists()) {
            val key = normalizePathKey(primary.absolutePath)
            roots.putIfAbsent(key, VolumeRoot(primary, isRemovable = false))
        }

        return roots.values.toList()
    }

    private fun normalizePathKey(path: String): String {
        return try {
            File(path).canonicalPath.lowercase()
        } catch (_: Exception) {
            path.lowercase()
        }
    }

    fun resolvePickedUri(uri: Uri): PdfDocumentItem? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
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
    }

    private data class VolumeRoot(
        val root: File,
        val isRemovable: Boolean
    )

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
            val lowerName = dirName.lowercase()
            if (lowerName == "lost.dir" || lowerName == "trash" || lowerName == "\$recycle.bin") {
                return true
            }
            if (depth == 0 && lowerName in TOP_LEVEL_NON_PDF_DIRS) {
                return true
            }
            if (lowerName in MESSENGER_MEDIA_ONLY_DIRS) {
                return true
            }
            val normalized = fullPath.replace('\\', '/').lowercase()
            // Android/data and Android/obb are restricted by OS & contain app caches; keep Android/media (WhatsApp/Telegram)
            if (normalized.endsWith("/android/data") || normalized.endsWith("/android/obb")) {
                return true
            }
            return false
        }

        fun classifyFolderLabel(path: String, isRemovableVolume: Boolean = false): String {
            val normalized = path.replace('\\', '/')
            val lower = normalized.lowercase()
            return when {
                lower.contains("whatsapp") -> "WhatsApp"
                lower.contains("telegram") -> "Telegram"
                lower.contains("/download/") || lower.endsWith("/download") ||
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

object PdfFileDeleter {

    suspend fun deletePhysicalFile(
        context: Context,
        uriString: String,
        localPath: String?
    ): Boolean = withContext(Dispatchers.IO) {
        var deleted = false

        val targetFile = localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (targetFile != null) {
            if (targetFile.exists()) {
                deleted = try {
                    targetFile.delete()
                } catch (_: Exception) {
                    false
                }
            } else if (targetFile.parentFile?.canRead() == true) {
                // Only treat as already deleted if we actually have direct directory visibility
                deleted = true
            }

            // Clean up MediaStore index entry matching this path
            val mediaRowsDeleted = try {
                context.contentResolver.delete(
                    MediaStore.Files.getContentUri("external"),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(targetFile.absolutePath)
                )
            } catch (_: Exception) {
                0
            }
            if (!deleted && mediaRowsDeleted > 0 && uriString.isBlank()) {
                deleted = true
            }

            if (deleted && uriString.startsWith("content://", ignoreCase = true)) {
                try {
                    context.contentResolver.delete(Uri.parse(uriString), null, null)
                } catch (_: Exception) {
                }
            }

            if (deleted) {
                try {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        null,
                        null
                    )
                } catch (_: Exception) {
                }
            }
        }

        if (!deleted && uriString.isNotBlank()) {
            val uri = Uri.parse(uriString)
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val f = uri.path?.let { File(it) }
                if (f != null) {
                    deleted = when {
                        f.exists() -> try {
                            f.delete()
                        } catch (_: Exception) {
                            false
                        }
                        f.parentFile?.canRead() == true -> true
                        else -> false
                    }
                }
            } else if (uri.scheme.equals("content", ignoreCase = true)) {
                deleted = try {
                    context.contentResolver.delete(uri, null, null) > 0
                } catch (_: Exception) {
                    false
                }
                if (!deleted) {
                    deleted = try {
                        if (DocumentsContract.isDocumentUri(context, uri)) {
                            DocumentsContract.deleteDocument(context.contentResolver, uri)
                        } else {
                            false
                        }
                    } catch (_: Exception) {
                        false
                    }
                }
            }
        }

        deleted
    }
}

object PdfFileRenamer {

    suspend fun renamePhysicalFile(
        context: Context,
        document: PdfDocumentItem,
        requestedName: String
    ): RenamePdfResult = withContext(Dispatchers.IO) {
        val trimmed = requestedName.trim()
        if (trimmed.isBlank()) {
            return@withContext RenamePdfResult.Error("Nama file tidak boleh kosong.")
        }

        val sanitizedTitle = IntentPdfImporter.sanitizePdfName(trimmed)
        if (sanitizedTitle.removeSuffix(".pdf").isBlank()) {
            return@withContext RenamePdfResult.Error("Nama file tidak valid.")
        }

        val uri = Uri.parse(document.uriString)
        val hasContentUri = uri.scheme.equals("content", ignoreCase = true)

        val sourceFile = document.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            ?: if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { File(it) }
            } else {
                null
            }

        var localRenameAttemptedFailed = false
        var sawMissingSourceFile = false

        if (sourceFile != null) {
            if (!sourceFile.exists() || !sourceFile.isFile) {
                sawMissingSourceFile = true
                if (!hasContentUri) {
                    return@withContext RenamePdfResult.Error("File PDF asli tidak ditemukan di penyimpanan.")
                }
            } else {
                val parentDir = sourceFile.parentFile
                    ?: return@withContext RenamePdfResult.Error("Folder penyimpanan file tidak valid.")

                val savedDirCanonical = runCatching {
                    File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME).canonicalPath
                }.getOrNull()
                val parentCanonical = runCatching { parentDir.canonicalPath }.getOrNull()
                val isSavedInternal = savedDirCanonical != null && parentCanonical == savedDirCanonical

                val targetDiskFileName = if (isSavedInternal && sourceFile.name.contains("__")) {
                    val prefix = sourceFile.name.substringBefore("__")
                    "${prefix}__$sanitizedTitle"
                } else {
                    sanitizedTitle
                }

                val destFile = IntentPdfImporter.resolveConfinedTargetFile(parentDir, targetDiskFileName)
                    ?: return@withContext RenamePdfResult.Error("Nama file mengandung karakter tidak aman.")

                if (destFile.absolutePath == sourceFile.absolutePath) {
                    return@withContext RenamePdfResult.Success(
                        newDocKey = document.docKey,
                        newTitle = sanitizedTitle,
                        newUriString = document.uriString,
                        newLocalPath = sourceFile.absolutePath
                    )
                }

                val sameCaseOnly = destFile.absolutePath.equals(sourceFile.absolutePath, ignoreCase = true)
                if (destFile.exists() && !sameCaseOnly) {
                    return@withContext RenamePdfResult.Error(
                        "File bernama '$sanitizedTitle' sudah ada di folder yang sama."
                    )
                }

                val renamed = try {
                    if (sameCaseOnly) {
                        val tempFile = IntentPdfImporter.resolveConfinedTargetFile(
                            parentDir,
                            ".tmp_rename_${System.currentTimeMillis()}_$targetDiskFileName"
                        )
                        if (tempFile != null && sourceFile.renameTo(tempFile)) {
                            tempFile.renameTo(destFile)
                        } else {
                            false
                        }
                    } else {
                        sourceFile.renameTo(destFile)
                    }
                } catch (_: Exception) {
                    false
                }

                if (renamed) {
                    val destCanonical = runCatching { destFile.canonicalPath }.getOrDefault(destFile.absolutePath)
                    val newDocKey = if (isSavedInternal) {
                        "saved_${destFile.name}"
                    } else {
                        "file_${IntentPdfImporter.shortSha256(destCanonical.lowercase())}"
                    }

                    if (!isSavedInternal) {
                        try {
                            context.contentResolver.delete(
                                MediaStore.Files.getContentUri("external"),
                                "${MediaStore.MediaColumns.DATA} = ?",
                                arrayOf(sourceFile.absolutePath)
                            )
                        } catch (_: Exception) {
                        }

                        try {
                            MediaScannerConnection.scanFile(
                                context,
                                arrayOf(sourceFile.absolutePath, destCanonical),
                                arrayOf(null, "application/pdf"),
                                null
                            )
                        } catch (_: Exception) {
                        }
                    }

                    return@withContext RenamePdfResult.Success(
                        newDocKey = newDocKey,
                        newTitle = sanitizedTitle,
                        newUriString = Uri.fromFile(destFile).toString(),
                        newLocalPath = destCanonical
                    )
                }

                if (isSavedInternal || !hasContentUri) {
                    return@withContext RenamePdfResult.Error(
                        "Gagal mengganti nama file. Periksa izin penyimpanan aplikasi."
                    )
                }
                localRenameAttemptedFailed = true
            }
        }

        // Fallback for content:// URIs (DocumentsProvider or MediaStore under Scoped Storage)
        if (hasContentUri) {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                return@withContext try {
                    val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, sanitizedTitle)
                    if (renamedUri != null) {
                        RenamePdfResult.Success(
                            newDocKey = "uri_${IntentPdfImporter.shortSha256(renamedUri.toString())}",
                            newTitle = sanitizedTitle,
                            newUriString = renamedUri.toString(),
                            newLocalPath = null
                        )
                    } else {
                        RenamePdfResult.Error("Penyedia dokumen tidak mendukung penggantian nama.")
                    }
                } catch (_: SecurityException) {
                    RenamePdfResult.Error("Izin untuk mengganti nama dokumen pada penyimpanan ini ditolak.")
                } catch (_: Exception) {
                    RenamePdfResult.Error("Gagal mengganti nama dokumen pada penyimpanan ini.")
                }
            }

            if (uri.authority == MediaStore.AUTHORITY || uri.host == MediaStore.AUTHORITY) {
                return@withContext try {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, sanitizedTitle)
                    }
                    val updatedRows = context.contentResolver.update(uri, values, null, null)
                    if (updatedRows > 0) {
                        var resolvedTitle = sanitizedTitle
                        var resolvedPath = document.localPath
                        try {
                            @Suppress("DEPRECATION")
                            val projection = arrayOf(
                                MediaStore.MediaColumns.DISPLAY_NAME,
                                MediaStore.MediaColumns.DATA
                            )
                            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                                    val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                                    if (nameIdx >= 0) {
                                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                                            resolvedTitle = it
                                        }
                                    }
                                    if (dataIdx >= 0) {
                                        cursor.getString(dataIdx)?.takeIf { it.isNotBlank() }?.let {
                                            resolvedPath = it
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {
                        }
                        val preservedKey = if (document.docKey.startsWith("media_")) {
                            document.docKey
                        } else {
                            "uri_${IntentPdfImporter.shortSha256(uri.toString())}"
                        }
                        RenamePdfResult.Success(
                            newDocKey = preservedKey,
                            newTitle = resolvedTitle,
                            newUriString = uri.toString(),
                            newLocalPath = resolvedPath
                        )
                    } else if (sawMissingSourceFile && !localRenameAttemptedFailed) {
                        RenamePdfResult.Error("File PDF asli tidak ditemukan di penyimpanan.")
                    } else {
                        RenamePdfResult.Error(
                            "Gagal mengganti nama file. Periksa izin penyimpanan aplikasi."
                        )
                    }
                } catch (_: SecurityException) {
                    RenamePdfResult.Error(
                        "Android membatasi ganti nama file dari aplikasi lain. Aktifkan izin Akses Semua File di Pengaturan."
                    )
                } catch (_: Exception) {
                    RenamePdfResult.Error("Gagal mengganti nama dokumen di MediaStore.")
                }
            }
        }

        if (sawMissingSourceFile) {
            return@withContext RenamePdfResult.Error("File PDF asli tidak ditemukan di penyimpanan.")
        }
        if (localRenameAttemptedFailed) {
            return@withContext RenamePdfResult.Error("Gagal mengganti nama file. Periksa izin penyimpanan aplikasi.")
        }

        RenamePdfResult.Error("Lokasi file tidak dapat diakses untuk diganti namanya.")
    }
}
