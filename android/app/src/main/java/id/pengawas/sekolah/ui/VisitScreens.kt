package id.pengawas.sekolah.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.Answer
import id.pengawas.sekolah.data.Repository

@Composable
fun IndicatorListScreen(repository: Repository, visitId: String, open: (String) -> Unit) {
    val indicators = remember { repository.indicators() }
    val answers = remember { repository.answers(visitId) }
    val filled = answers.values.count { it.score != null }
    val visit = remember { repository.visit(visitId) }
    val followUps = remember { repository.followUps(visit.schoolId, visitId) }
    Screen("Indikator: $filled dari ${indicators.size}") {
        LocationSection(repository, visitId)
        if (followUps.isNotEmpty()) {
            val checked = followUps.count { it.status != null }
            OutlinedButton(onClick = { open("rtl|$visitId") }) {
                Text("Cek tindak lanjut: $checked dari ${followUps.size}")
            }
        }
        indicators.groupBy { it.group }.forEach { (group, items) ->
            Text(group, style = MaterialTheme.typography.titleMedium)
            items.forEach { item ->
                Card(
                    onClick = { open("indikator|$visitId|${item.order}") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${item.order}. ${item.aspect}")
                        Text("Skor: ${answers[item.id]?.score ?: "belum diisi"}")
                    }
                }
            }
        }
        Button(onClick = { open("tinjau|$visitId") }) { Text("Tinjau dan tanda tangan") }
    }
}

/** onMove menerima nomor indikator tujuan, atau null untuk kembali ke daftar. */
@Composable
fun IndicatorScreen(
    repository: Repository, visitId: String, order: Int, onMove: (Int?) -> Unit,
) = key(order) {
    val indicators = remember { repository.indicators() }
    val item = indicators.first { it.order == order }
    var answer by remember { mutableStateOf(repository.answers(visitId)[item.id] ?: Answer()) }

    // Setiap perubahan langsung disimpan.
    fun update(new: Answer) {
        answer = new
        repository.saveAnswer(visitId, item.id, new)
    }

    Screen("${item.order}. ${item.aspect}") {
        Text(item.component, style = MaterialTheme.typography.labelLarge)
        Text(item.text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..4).forEach { score ->
                val size = Modifier.weight(1f).height(56.dp)
                val click = { update(answer.copy(score = score)) }
                if (answer.score == score) Button(click, size) { Text("$score") }
                else OutlinedButton(click, size) { Text("$score") }
            }
        }
        Field("Catatan / temuan", answer.note, lines = 3) { update(answer.copy(note = it)) }
        Field("Rekomendasi", answer.recommendation, lines = 3) {
            update(answer.copy(recommendation = it))
        }
        PhotoSection(repository, visitId, item.id) 
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (order > 1) OutlinedButton(onClick = { onMove(order - 1) }) { Text("Sebelumnya") }
            if (order < indicators.size) Button(onClick = { onMove(order + 1) }) { Text("Berikutnya") }
            else Button(onClick = { onMove(null) }) { Text("Selesai") }
        }
    }
}
