package id.pengawas.sekolah.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.loadImage
import id.pengawas.sekolah.newFile
import id.pengawas.sekolah.shareUri
import java.io.File

@Composable
fun PhotoSection(repository: Repository, visitId: String, indicatorId: String) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf(repository.photos(visitId, indicatorId)) }
    // Disimpan agar tetap ada bila aplikasi ditutup sistem saat kamera terbuka.
    var pending by rememberSaveable { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (saved) {
            repository.addPhoto(visitId, indicatorId, pending)
            photos = repository.photos(visitId, indicatorId)
        } else {
            File(pending).delete()
        }
    }

    photos.forEach { photo ->
        val bitmap = remember(photo.id) { loadImage(photo.path, 800) }
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), "Foto bukti", Modifier.fillMaxWidth().height(200.dp))
        }
        TextButton(onClick = {
            repository.deletePhoto(visitId, photo.id)
            photos = repository.photos(visitId, indicatorId)
        }) { Text("Hapus foto") }
    }
    OutlinedButton(onClick = {
        val file = newFile(context, "foto", "jpg")
        pending = file.path
        failed = runCatching { camera.launch(shareUri(context, file)) }.isFailure
    }) { Text("Ambil foto") }
    if (failed) Text("Aplikasi kamera tidak bisa dibuka.")
}
