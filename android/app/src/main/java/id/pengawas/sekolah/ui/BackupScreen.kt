package id.pengawas.sekolah.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import id.pengawas.sekolah.backup.DRIVE_SCOPE
import id.pengawas.sekolah.backup.Drive
import id.pengawas.sekolah.backup.restoreBackup
import id.pengawas.sekolah.backup.writeBackup
import id.pengawas.sekolah.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val BACKUP = "cadangkan"
private const val RESTORE = "pulihkan"

@Composable
fun BackupScreen(repository: Repository, onRestored: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val scope = rememberCoroutineScope()
    var action by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    // Jangan sampai layar ditinggalkan saat data sedang disalin.
    BackHandler(enabled = busy) {}

    fun run(token: String) {
        scope.launch {
            val temp = File(context.cacheDir, "cadangan.zip")
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val drive = Drive(token)
                    if (action == BACKUP) {
                        repository.close()
                        writeBackup(context, temp)
                        val format = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
                        drive.upload(temp, LocalDateTime.now().format(format))
                    } else {
                        val latest = drive.backups().firstOrNull()
                            ?: error("Belum ada cadangan di akun ini.")
                        drive.download(latest, temp)
                        repository.close()
                        restoreBackup(context, temp)
                    }
                }
            }
            temp.delete()
            busy = false
            result.onSuccess {
                if (action == BACKUP) message = "Cadangan tersimpan di Drive." else onRestored()
            }.onFailure { message = "Gagal: ${it.message}" }
        }
    }

    fun failed(error: Throwable?) {
        busy = false
        message = "Tidak bisa masuk ke Google: ${error?.message ?: "dibatalkan"}"
    }

    val consent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { response ->
        runCatching {
            Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(response.data).accessToken!!
        }.onSuccess { busy = true; run(it) }.onFailure { failed(it) }
    }

    fun authorize(next: String) {
        action = next
        busy = true
        message = ""
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
            .build()
        Identity.getAuthorizationClient(activity).authorize(request)
            .addOnSuccessListener { result ->
                val intent = result.pendingIntent
                if (result.hasResolution() && intent != null) {
                    consent.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                } else {
                    result.accessToken?.let(::run) ?: failed(null)
                }
            }
            .addOnFailureListener { failed(it) }
    }

    Screen("Cadangan Drive") {
        Text("Data dan foto disalin ke Google Drive milik Anda. Lima cadangan terakhir disimpan.")
        Button(
            onClick = {
                if (repository.hasVisits()) authorize(BACKUP)
                else message = "Belum ada visitasi untuk dicadangkan."
            },
            enabled = !busy,
        ) { Text("Cadangkan sekarang") }
        OutlinedButton(onClick = { confirm = true }, enabled = !busy) { Text("Pulihkan dari Drive") }
        if (busy) Text("Sedang bekerja, jangan tutup aplikasi…")
        if (message.isNotEmpty()) Text(message)
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Ganti data di HP?") },
            text = { Text("Semua data di HP ini akan diganti dengan cadangan terbaru di Drive.") },
            confirmButton = {
                TextButton(onClick = { confirm = false; authorize(RESTORE) }) { Text("Pulihkan") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } },
        )
    }
}
