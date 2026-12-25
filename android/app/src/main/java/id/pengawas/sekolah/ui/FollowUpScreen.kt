package id.pengawas.sekolah.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.FOLLOW_UP_STATUSES
import id.pengawas.sekolah.data.Repository

@Composable
fun FollowUpScreen(repository: Repository, visitId: String, onDone: () -> Unit) {
    val schoolId = remember { repository.visit(visitId).schoolId }
    var items by remember { mutableStateOf(repository.followUps(schoolId, visitId)) }
    Screen("Cek tindak lanjut") {
        items.forEach { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${item.visitDate} · ${item.aspect}", style = MaterialTheme.typography.labelLarge)
                    Text(item.recommendation)
                    Text("Status sebelumnya: ${item.previous}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FOLLOW_UP_STATUSES.forEach { status ->
                            FilterChip(
                                selected = item.status == status,
                                onClick = {
                                    repository.saveFollowUp(visitId, item.answerId, status)
                                    items = repository.followUps(schoolId, visitId)
                                },
                                label = { Text(status.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                }
            }
        }
        Button(onClick = onDone) { Text("Lanjut ke indikator") }
    }
}
