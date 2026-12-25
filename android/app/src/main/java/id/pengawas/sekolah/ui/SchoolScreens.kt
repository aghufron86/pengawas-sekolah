package id.pengawas.sekolah.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.data.STAGES

private fun label(stage: String) =
    stage.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
fun ProfileScreen(repository: Repository, onRestore: () -> Unit, onSaved: () -> Unit) = Screen("Profil pengawas") {
    var name by rememberSaveable { mutableStateOf("") }
    var nip by rememberSaveable { mutableStateOf("") }
    Field("Nama", name) { name = it }
    Field("NIP (boleh kosong)", nip) { nip = it }
    Button(
        onClick = { repository.saveSupervisor(name.trim(), nip.trim()); onSaved() },
        enabled = name.isNotBlank(),
    ) { Text("Simpan") }
    TextButton(onClick = onRestore) { Text("Sudah punya cadangan? Pulihkan") }
}

@Composable
fun HomeScreen(repository: Repository, open: (String) -> Unit) = Screen("Sekolah binaan") {
    val schools = remember { repository.schools() }
    if (schools.isEmpty()) Text("Belum ada sekolah.")
    schools.forEach { school ->
        Card(onClick = { open("sekolah|${school.id}") }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(school.name, style = MaterialTheme.typography.titleMedium)
                Text("NPSN ${school.npsn ?: "-"}")
            }
        }
    }
    Button(onClick = { open("tambah") }) { Text("Tambah sekolah") }
    OutlinedButton(onClick = { open("cadangan") }) { Text("Cadangan Drive") }
}

@Composable
fun AddSchoolScreen(repository: Repository, onSaved: () -> Unit) = Screen("Tambah sekolah") {
    var name by rememberSaveable { mutableStateOf("") }
    var npsn by rememberSaveable { mutableStateOf("") }
    var principal by rememberSaveable { mutableStateOf("") }
    var failed by rememberSaveable { mutableStateOf(false) }
    Field("Nama sekolah", name) { name = it }
    Field("NPSN", npsn) { npsn = it; failed = false }
    Field("Kepala sekolah", principal) { principal = it }
    if (failed) Text("NPSN sudah terdaftar.", color = MaterialTheme.colorScheme.error)
    Button(
        onClick = {
            if (repository.addSchool(name.trim(), npsn.trim(), principal.trim())) onSaved()
            else failed = true
        },
        enabled = name.isNotBlank(),
    ) { Text("Simpan") }
}

@Composable
fun SchoolScreen(repository: Repository, schoolId: String, open: (String) -> Unit) {
    val school = remember { repository.schools().first { it.id == schoolId } }
    val visits = remember { repository.visits(schoolId) }
    var stage by rememberSaveable { mutableStateOf(STAGES.first()) }
    Screen(school.name) {
        Text("Kepala sekolah: ${school.principal ?: "-"}")
        Text("Rekomendasi belum selesai: ${repository.followUps(schoolId).size}")
        Text("Visitasi baru", style = MaterialTheme.typography.titleMedium)
        STAGES.forEach {
            FilterChip(selected = it == stage, onClick = { stage = it }, label = { Text(label(it)) })
        }
        Button(onClick = {
            val id = repository.createVisit(schoolId, stage)
            open("visitasi|$id")
            // Cek tindak lanjut tampil lebih dulu bila ada rekomendasi lama.
            if (repository.followUps(schoolId, id).isNotEmpty()) open("rtl|$id")
        }) {
            Text("Mulai visitasi")
        }
        Text("Riwayat", style = MaterialTheme.typography.titleMedium)
        if (visits.isEmpty()) Text("Belum ada visitasi.")
        visits.forEach { visit ->
            Card(onClick = { open((if (visit.final) "laporan|" else "visitasi|") + visit.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${visit.date} · ${label(visit.stage)}")
                    Text("${visit.filled} indikator terisi · ${if (visit.final) "final" else "draf"}")
                }
            }
        }
    }
}
