package id.pengawas.sekolah.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.data.Signature
import id.pengawas.sekolah.newFile
import java.io.File

private class Pad {
    val strokes: SnapshotStateList<SnapshotStateList<Offset>> = mutableStateListOf()
    var size = IntSize.Zero

    fun save(file: File) {
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; strokeWidth = 6f; strokeCap = Paint.Cap.ROUND
        }
        strokes.forEach { points ->
            points.zipWithNext { a, b -> canvas.drawLine(a.x, a.y, b.x, b.y, paint) }
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@Composable
private fun SignaturePad(title: String, pad: Pad) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    ComposeCanvas(
        Modifier
            .fillMaxWidth()
            .height(160.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline)
            .clipToBounds()
            .onSizeChanged { pad.size = it }
            .pointerInput(pad) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val points = mutableStateListOf(down.position)
                    pad.strokes.add(points)
                    drag(down.id) { points.add(it.position); it.consume() }
                }
            },
    ) {
        pad.strokes.forEach { points ->
            points.zipWithNext { a, b ->
                drawLine(androidx.compose.ui.graphics.Color.Black, a, b, 6f, StrokeCap.Round)
            }
        }
    }
    TextButton(onClick = { pad.strokes.clear() }) { Text("Ulangi tanda tangan") }
}

@Composable
fun ReviewScreen(repository: Repository, visitId: String, onFinal: () -> Unit) {
    val context = LocalContext.current
    val visit = remember { repository.visit(visitId) }
    val indicators = remember { repository.indicators() }
    val answers = remember { repository.answers(visitId) }
    var principal by rememberSaveable { mutableStateOf(visit.principal.orEmpty()) }
    var confirm by remember { mutableStateOf(false) }
    val supervisorPad = remember { Pad() }
    val principalPad = remember { Pad() }
    val empty = indicators.filter { answers[it.id]?.score == null }
    // Satu titik saja belum dianggap tanda tangan.
    val signed = listOf(supervisorPad, principalPad).all { pad -> pad.strokes.any { it.size > 1 } }

    Screen("Tinjau dan tanda tangan") {
        Text("${visit.schoolName} · ${visit.date}")
        Text("Terisi ${indicators.size - empty.size} dari ${indicators.size} indikator")
        if (empty.isNotEmpty()) {
            Text("Belum diisi: nomor ${empty.joinToString { it.order.toString() }}")
        }
        val unchecked = repository.followUps(visit.schoolId, visitId).count { it.status == null }
        if (unchecked > 0) Text("Tindak lanjut belum dicek: $unchecked")
        if (visit.location == null) Text("Lokasi belum direkam.")
        SignaturePad("Pengawas: ${visit.supervisor}", supervisorPad)
        Field("Nama kepala sekolah", principal) { principal = it }
        SignaturePad("Kepala sekolah", principalPad)
        Button(onClick = { confirm = true }, enabled = signed && principal.isNotBlank()) {
            Text("Kunci menjadi final")
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Kunci visitasi?") },
            text = { Text("Setelah final, isian tidak bisa diubah.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    val signatures = listOf(
                        Triple("pengawas", visit.supervisor, supervisorPad),
                        Triple("kepala_sekolah", principal.trim(), principalPad),
                    ).map { (role, name, pad) ->
                        val file = newFile(context, "ttd", "png")
                        pad.save(file)
                        Signature(role, name, file.path)
                    }
                    repository.finalizeVisit(visitId, signatures)
                    onFinal()
                }) { Text("Kunci") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } },
        )
    }
}
