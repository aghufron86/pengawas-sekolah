package id.pengawas.sekolah.backup

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"
private const val PREFIX = "pengawas-cadangan-"
private const val KEEP = 5
private const val API = "https://www.googleapis.com/drive/v3/files"

data class DriveFile(val id: String, val name: String)

/** Dengan izin drive.file, aplikasi hanya bisa melihat file buatannya sendiri. */
class Drive(private val token: String) {
    private fun connect(url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.check(): HttpURLConnection {
        if (responseCode !in 200..299) {
            val detail = errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            throw IOException("Drive menjawab $responseCode. ${detail.take(200)}")
        }
        return this
    }

    /** Cadangan terbaru ada di urutan pertama. */
    fun backups(): List<DriveFile> {
        val query = URLEncoder.encode("name contains '$PREFIX' and trashed = false", "UTF-8")
        val body = connect("$API?q=$query&orderBy=createdTime%20desc&pageSize=100&fields=files(id,name)")
            .check().inputStream.bufferedReader().use { it.readText() }
        val files = JSONObject(body).getJSONArray("files")
        return (0 until files.length()).map {
            val file = files.getJSONObject(it)
            DriveFile(file.getString("id"), file.getString("name"))
        }
    }

    fun upload(file: File, stamp: String) {
        val start = connect(
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable", "POST",
        ).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        val metadata = JSONObject().put("name", "$PREFIX$stamp.zip")
        start.outputStream.use { it.write(metadata.toString().toByteArray()) }
        val session = start.check().getHeaderField("Location")
            ?: throw IOException("Drive tidak memberi alamat unggah")

        val send = connect(session, "PUT").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/zip")
            setFixedLengthStreamingMode(file.length())
        }
        send.outputStream.use { output -> file.inputStream().use { it.copyTo(output) } }
        send.check()

        // Simpan beberapa cadangan terakhir saja.
        backups().drop(KEEP).forEach { connect("$API/${it.id}", "DELETE").check() }
    }

    fun download(file: DriveFile, target: File) {
        connect("$API/${file.id}?alt=media").check().inputStream.use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
    }
}
