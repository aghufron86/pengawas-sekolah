package id.pengawas.sekolah.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.Repository

/** Navigasi sederhana: tumpukan rute berupa teks, mis. "sekolah|ID". */
@Composable
fun App(repository: Repository) {
    var stack by rememberSaveable {
        mutableStateOf(arrayListOf(if (repository.hasSupervisor()) "beranda" else "profil"))
    }
    val open: (String) -> Unit = { route -> stack = ArrayList(stack + route) }
    val back: () -> Unit = { stack = ArrayList(stack.dropLast(1)) }
    BackHandler(enabled = stack.size > 1, onBack = back)

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            val route = stack.last().split("|")
            when (route[0]) {
                "profil" -> ProfileScreen(repository, { open("cadangan") }) { stack = arrayListOf("beranda") }
                "beranda" -> HomeScreen(repository, open)
                "cadangan" -> BackupScreen(repository) {
                    stack = arrayListOf(if (repository.hasSupervisor()) "beranda" else "profil")
                }
                "tambah" -> AddSchoolScreen(repository, back)
                "sekolah" -> SchoolScreen(repository, route[1], open)
                "visitasi" -> IndicatorListScreen(repository, route[1], open)
                "tinjau" -> ReviewScreen(repository, route[1]) {
                    // Kembali ke daftar tidak diperlukan lagi setelah final.
                    stack = ArrayList(stack.dropLast(2) + "laporan|${route[1]}")
                }
                "laporan" -> ReportScreen(repository, route[1])
                "rtl" -> FollowUpScreen(repository, route[1], back)
                "indikator" -> IndicatorScreen(repository, route[1], route[2].toInt()) { next ->
                    if (next == null) back()
                    else stack = ArrayList(stack.dropLast(1) + "indikator|${route[1]}|$next")
                }
            }
        }
    }
}

@Composable
fun Screen(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
fun Field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        minLines = lines,
        singleLine = lines == 1,
        modifier = Modifier.fillMaxWidth(),
    )
}
