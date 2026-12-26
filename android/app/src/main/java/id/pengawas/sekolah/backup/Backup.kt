package id.pengawas.sekolah.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val DATABASE = "pengawas.db"
private val FOLDERS = listOf("foto", "ttd")
// Hanya nama ini yang boleh ada di dalam cadangan.
private val ALLOWED = Regex("""pengawas\.db|(foto|ttd)/[A-Za-z0-9-]+\.(jpg|png)""")

/** Database harus sudah ditutup sebelum fungsi ini dipanggil. PDF tidak ikut karena bisa dibuat ulang. */
fun writeBackup(context: Context, target: File) {
    ZipOutputStream(target.outputStream()).use { zip ->
        fun add(name: String, file: File) {
            zip.putNextEntry(ZipEntry(name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        add(DATABASE, context.getDatabasePath(DATABASE))
        FOLDERS.forEach { folder ->
            File(context.filesDir, folder).listFiles()?.forEach { add("$folder/${it.name}", it) }
        }
    }
}

/** Mengganti seluruh data di HP. Cadangan diperiksa dulu sebelum data lama disentuh. */
fun restoreBackup(context: Context, source: File) {
    val staging = File(context.cacheDir, "pulih")
    staging.deleteRecursively()
    staging.mkdirs()
    try {
        ZipInputStream(source.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(ALLOWED.matches(entry.name)) { "Cadangan tidak dikenali" }
                val file = File(staging, entry.name).apply { parentFile!!.mkdirs() }
                file.outputStream().use { zip.copyTo(it) }
            }
        }
        val restored = File(staging, DATABASE)
        require(restored.isFile) { "Cadangan tidak berisi database" }
        // Lokasi file di HP baru bisa berbeda, jadi disesuaikan.
        SQLiteDatabase.openDatabase(restored.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            listOf("foto" to "foto", "tanda_tangan" to "ttd").forEach { (table, folder) ->
                val paths = db.rawQuery("SELECT id, path_lokal FROM $table", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
                }
                paths.forEach { (id, old) ->
                    val path = File(File(context.filesDir, folder), File(old).name).path
                    db.execSQL("UPDATE $table SET path_lokal = ? WHERE id = ?", arrayOf(path, id))
                }
            }
        }
        context.deleteDatabase(DATABASE)
        restored.copyTo(context.getDatabasePath(DATABASE).apply { parentFile!!.mkdirs() })
        (FOLDERS + "laporan").forEach { File(context.filesDir, it).deleteRecursively() }
        FOLDERS.forEach { folder ->
            val from = File(staging, folder)
            if (from.exists()) from.copyRecursively(File(context.filesDir, folder))
        }
    } finally {
        staging.deleteRecursively()
    }
}
