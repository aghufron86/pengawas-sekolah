package id.pengawas.sekolah.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.pdf.createReport
import id.pengawas.sekolah.shareUri

private fun start(context: Context, intent: Intent): Boolean = runCatching {
    context.startActivity(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}.isSuccess

@Composable
fun ReportScreen(repository: Repository, visitId: String) {
    val context = LocalContext.current
    val visit = remember { repository.visit(visitId) }
    // Dibuat ulang dari data yang sudah terkunci setiap layar ini dibuka.
    val file = remember { createReport(context, repository, visitId) }
    var message by remember { mutableStateOf("") }

    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { target ->
        if (target != null) {
            val result = runCatching {
                context.contentResolver.openOutputStream(target)!!.use { output ->
                    file.inputStream().use { it.copyTo(output) }
                }
            }
            message = if (result.isSuccess) "PDF tersimpan." else "PDF gagal disimpan."
        }
    }

    Screen("Berita Acara") {
        Text("${visit.schoolName} · ${visit.date}")
        Button(onClick = {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(shareUri(context, file), "application/pdf")
            if (!start(context, intent)) message = "Tidak ada aplikasi pembaca PDF."
        }) { Text("Buka PDF") }
        OutlinedButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, shareUri(context, file))
            send.clipData = android.content.ClipData.newRawUri("", shareUri(context, file))
            if (!start(context, Intent.createChooser(send, "Bagikan PDF"))) {
                message = "Tidak bisa membagikan PDF."
            }
        }) { Text("Bagikan") }
        OutlinedButton(onClick = {
            save.launch("Berita Acara ${visit.schoolName} ${visit.date}.pdf".replace('/', '-'))
        }) { Text("Simpan ke HP") }
        if (message.isNotEmpty()) Text(message)
    }
}
