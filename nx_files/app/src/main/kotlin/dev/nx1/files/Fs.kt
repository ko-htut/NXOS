package dev.nx1.files

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

/** A file or folder as listed. */
data class Item(val file: File, val isDir: Boolean, val size: Long, val modified: Long, val children: Int = -1) {
    val name: String get() = file.name
    val kind: Kind get() = if (isDir) Kind.FOLDER else Fs.kind(file.name)
}

enum class Kind { FOLDER, IMAGE, VIDEO, AUDIO, DOC, APK, ARCHIVE, OTHER }

/** The home screen's categories, read from MediaStore (which indexes all of shared storage). */
enum class Category(val selection: String, val args: Array<String> = emptyArray()) {
    IMAGES("${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"),
    VIDEOS("${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}"),
    AUDIO("${MediaStore.Files.FileColumns.MEDIA_TYPE}=${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}"),
    DOCUMENTS("(${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'text/%' OR ${MediaStore.Files.FileColumns.MIME_TYPE} IN (?,?,?,?,?,?,?,?))",
        arrayOf("application/pdf", "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/rtf")),
    DOWNLOADS("${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE 'Download/%'"),
    APKS("${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.apk'"),
}

enum class Sort { NAME, DATE, SIZE }

/**
 * File work for NX Files: listing folders (with All files access), MediaStore queries for categories, recent files
 * and search, and copy / move / rename / delete / new folder, keeping MediaStore up to date by scanning.
 */
object Fs {
    val root: File get() = Environment.getExternalStorageDirectory()

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun mime(name: String): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(name)) ?: when (ext(name)) {
        "apk" -> "application/vnd.android.package-archive"
        else -> "*/*"
    }

    fun kind(name: String): Kind {
        val m = mime(name)
        return when {
            m.startsWith("image/") -> Kind.IMAGE
            m.startsWith("video/") -> Kind.VIDEO
            m.startsWith("audio/") -> Kind.AUDIO
            ext(name) == "apk" -> Kind.APK
            ext(name) in setOf("zip", "rar", "7z", "tar", "gz", "xz", "bz2") -> Kind.ARCHIVE
            m.startsWith("text/") || ext(name) in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "odt", "epub", "csv", "json", "xml") -> Kind.DOC
            else -> Kind.OTHER
        }
    }

    fun item(f: File): Item = if (f.isDirectory) Item(f, true, 0, f.lastModified(), f.list()?.size ?: 0)
        else Item(f, false, f.length(), f.lastModified())

    fun list(dir: File, hidden: Boolean, sort: Sort): List<Item> =
        sorted((dir.listFiles() ?: emptyArray()).filter { hidden || !it.name.startsWith(".") }.map { item(it) }, sort)

    /** Folders first, then by [sort] (name A–Z, newest, largest). */
    fun sorted(items: List<Item>, sort: Sort): List<Item> = items.sortedWith(compareBy<Item> { !it.isDir }.then(when (sort) {
        Sort.NAME -> compareBy { it.name.lowercase(Locale.ROOT) }
        Sort.DATE -> compareByDescending { it.modified }
        Sort.SIZE -> compareByDescending<Item> { it.size }.thenBy { it.name.lowercase(Locale.ROOT) }
    }))

    /** Space on the phone: used, total (bytes), counted like Settings → Storage (the whole device, system included). */
    fun space(c: Context): Pair<Long, Long> = runCatching {
        val s = c.getSystemService(android.app.usage.StorageStatsManager::class.java)
        val total = s.getTotalBytes(android.os.storage.StorageManager.UUID_DEFAULT)
        (total - s.getFreeBytes(android.os.storage.StorageManager.UUID_DEFAULT)) to total
    }.getOrElse { StatFs(root.path).let { (it.totalBytes - it.availableBytes) to it.totalBytes } }

    // -- MediaStore -----------------------------------------------------------------------------------------------------

    private val FILES: Uri by lazy { MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL) }

    @Suppress("DEPRECATION")
    private fun query(c: Context, selection: String, args: Array<String>, order: String, limit: Int = 2000): List<Item> {
        val out = mutableListOf<Item>()
        val sel = "($selection) AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.%'"
        runCatching {
            c.contentResolver.query(FILES, arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED), sel, args, "$order LIMIT $limit")?.use { cur ->
                while (cur.moveToNext()) {
                    val f = File(cur.getString(0) ?: continue)
                    if (f.isFile) out += Item(f, false, cur.getLong(1), cur.getLong(2) * 1000)
                }
            }
        }
        return out
    }

    fun category(c: Context, cat: Category) = query(c, cat.selection, cat.args, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")

    fun count(c: Context, cat: Category): Int = runCatching {
        c.contentResolver.query(FILES, arrayOf(MediaStore.Files.FileColumns._ID),
            "(${cat.selection}) AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL", cat.args, null)?.use { it.count }
    }.getOrNull() ?: 0

    /** Files changed in the last 30 days, newest first. */
    fun recent(c: Context, limit: Int = 12) = query(c,
        "${MediaStore.Files.FileColumns.DATE_MODIFIED} > ${System.currentTimeMillis() / 1000 - 30 * 86400}", emptyArray(),
        "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", limit)

    fun search(c: Context, q: String) = query(c, "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?", arrayOf("%$q%"),
        "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", 300)

    /** content:// uris for [files] (MediaStore; files it doesn't know yet are scanned first), in the same order. */
    @Suppress("DEPRECATION")
    fun uris(c: Context, files: List<File>, done: (List<Uri>) -> Unit) {
        val found = HashMap<String, Uri>()
        runCatching {
            files.chunked(100).forEach { chunk ->
                c.contentResolver.query(FILES, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA),
                    "${MediaStore.Files.FileColumns.DATA} IN (${chunk.joinToString(",") { "?" }})", chunk.map { it.path }.toTypedArray(), null)?.use { cur ->
                    while (cur.moveToNext()) found[cur.getString(1)] = ContentUris.withAppendedId(FILES, cur.getLong(0))
                }
            }
        }
        val missing = files.filter { it.path !in found }
        if (missing.isEmpty()) { done(files.mapNotNull { found[it.path] }); return }
        var left = missing.size
        MediaScannerConnection.scanFile(c, missing.map { it.path }.toTypedArray(), null) { path, uri ->
            synchronized(found) {
                if (uri != null) found[path] = uri
                if (--left == 0) done(files.mapNotNull { found[it.path] })
            }
        }
    }

    /** Every path in [files] (folders with all they hold); taken before a delete or move, to scan afterwards. */
    fun paths(files: Collection<File>) = files.flatMap { f -> if (f.isDirectory) f.walkTopDown().map { it.path }.toList() else listOf(f.path) }

    fun scan(c: Context, files: Collection<File>) = scanPaths(c, paths(files))

    /** Scanning a path that no longer exists removes it from MediaStore. */
    fun scanPaths(c: Context, paths: List<String>) {
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(c, paths.toTypedArray(), null, null)
    }

    // -- Changes --------------------------------------------------------------------------------------------------------

    /** A name in [dir] that is free: "photo.jpg", else "photo (1).jpg", "photo (2).jpg" … */
    fun freeName(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val base = if (name.contains('.') && !name.startsWith('.')) name.substringBeforeLast('.') else name
        val dot = if (base == name) "" else "." + name.substringAfterLast('.')
        var n = 1
        while (f.exists()) f = File(dir, "$base ($n)$dot").also { n++ }
        return f
    }

    /** True when [dir] is [f] or inside it (copying a folder into itself). */
    fun inside(dir: File, f: File) = dir.canonicalPath == f.canonicalPath || dir.canonicalPath.startsWith(f.canonicalPath + File.separator)

    /**
     * Copies or moves [files] into [dir], renaming on clashes; [progress] gets the bytes done of the total.
     * Returns the new files. Moves on the same storage are renames; otherwise copy then delete.
     */
    fun transfer(files: List<File>, dir: File, move: Boolean, progress: (Long, Long) -> Unit): List<File> {
        val total = files.sumOf { f -> if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length() }
        var done = 0L
        val out = mutableListOf<File>()
        for (src in files) {
            if (inside(dir, src)) continue
            if (move && src.parentFile?.canonicalPath == dir.canonicalPath) continue
            val dest = freeName(dir, src.name)
            if (move && src.renameTo(dest)) { out += dest; continue }
            src.walkTopDown().forEach { f ->
                val target = File(dest, f.relativeTo(src).path)
                if (f.isDirectory) target.mkdirs() else {
                    target.parentFile?.mkdirs()
                    f.inputStream().use { input -> target.outputStream().use { output ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            output.write(buf, 0, n); done += n; progress(done, total)
                        }
                    } }
                    target.setLastModified(f.lastModified())
                }
            }
            if (move) src.deleteRecursively()
            out += dest
        }
        return out
    }

    fun delete(files: List<File>) = files.all { it.deleteRecursively() }

    /** Renames [f] to [name] in place; null when the name is taken or invalid. */
    fun rename(f: File, name: String): File? {
        val n = name.trim()
        if (n.isEmpty() || '/' in n || n == "." || n == "..") return null
        val dest = File(f.parentFile, n)
        if (dest.exists() && dest.path != f.path) return null
        return if (f.renameTo(dest)) dest else null
    }

    fun mkdir(dir: File, name: String): File? {
        val n = name.trim()
        if (n.isEmpty() || '/' in n) return null
        val f = File(dir, n)
        return if (!f.exists() && f.mkdirs()) f else null
    }
}
