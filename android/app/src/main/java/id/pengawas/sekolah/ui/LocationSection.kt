package id.pengawas.sekolah.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import id.pengawas.sekolah.data.Location
import id.pengawas.sekolah.data.Repository
import java.util.Locale

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** Satelit GPS bekerja tanpa internet; jaringan dipakai bila GPS tidak diizinkan atau mati. */
@SuppressLint("MissingPermission")
private fun requestLocation(
    context: Context, cancel: CancellationSignal, onResult: (Location?) -> Unit,
) {
    val manager = context.getSystemService(LocationManager::class.java)
    val provider = when {
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        manager.allProviders.contains(LocationManager.NETWORK_PROVIDER) &&
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
            LocationManager.NETWORK_PROVIDER
        else -> return onResult(null)
    }
    LocationManagerCompat.getCurrentLocation(
        manager, provider, cancel, ContextCompat.getMainExecutor(context),
    ) { found ->
        onResult(found?.let { Location(it.latitude, it.longitude, it.accuracy.toDouble()) })
    }
}

@Composable
fun LocationSection(repository: Repository, visitId: String) {
    val context = LocalContext.current
    var location by remember { mutableStateOf(repository.visit(visitId).location) }
    var message by remember { mutableStateOf("") }
    val cancel = remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(Unit) { onDispose { cancel.value?.cancel() } }

    fun search() {
        cancel.value?.cancel()
        val signal = CancellationSignal().also { cancel.value = it }
        message = "Mencari lokasi…"
        val started = runCatching {
            requestLocation(context, signal) { found ->
                if (found == null) message = "Lokasi tidak didapat. Coba di luar ruangan."
                else {
                    repository.saveLocation(visitId, found)
                    location = found
                    message = ""
                }
            }
        }
        if (started.isFailure) message = "Lokasi tidak bisa diakses."
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) search() else message = "Izin lokasi ditolak."
    }

    location?.let {
        Text(String.format(Locale.US, "Lokasi: %.5f, %.5f (±%.0f m)", it.latitude, it.longitude, it.accuracy))
    }
    OutlinedButton(onClick = {
        permission.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }) { Text(if (location == null) "Rekam lokasi" else "Rekam ulang lokasi") }
    if (message.isNotEmpty()) Text(message)
}
