package id.pengawas.sekolah.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.loadImage
import java.io.File
import java.util.Locale

// A4 dalam satuan point.
private const val WIDTH = 595
private const val HEIGHT = 842
private const val MARGIN = 40

private class Writer(val document: PdfDocument) {
    private var number = 0
    private var page: PdfDocument.Page? = null
    private var y = MARGIN
    private val canvas: Canvas get() = page!!.canvas

    private fun newPage() {
        finish()
        number++
        page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
        y = MARGIN
    }

    fun finish() {
        page?.let(document::finishPage)
        page = null
    }

    fun space(height: Int) {
        if (page == null || y + height > HEIGHT - MARGIN) newPage()
    }

    /** Teks panjang dibungkus, dan berlanjut ke halaman berikutnya bila perlu. */
    fun text(value: String, size: Float = 10f, bold: Boolean = false) {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val layout = StaticLayout.Builder
            .obtain(value, 0, value.length, paint, WIDTH - 2 * MARGIN).build()
        var line = 0
        while (line < layout.lineCount) {
            space(layout.getLineBottom(line) - layout.getLineTop(line))
            val top = layout.getLineTop(line)
            var last = line
            while (last + 1 < layout.lineCount &&
                y + layout.getLineBottom(last + 1) - top <= HEIGHT - MARGIN
            ) last++
            val height = layout.getLineBottom(last) - top
            canvas.save()
            canvas.translate(MARGIN.toFloat(), (y - top).toFloat())
            canvas.clipRect(0, top, WIDTH - 2 * MARGIN, top + height)
            layout.draw(canvas)
            canvas.restore()
            y += height
            line = last + 1
        }
        y += 4
    }

    fun image(path: String, x: Int, maxWidth: Int, maxHeight: Int) {
        val bitmap = loadImage(path, 1000) ?: return
        val scale = minOf(maxWidth.toFloat() / bitmap.width, maxHeight.toFloat() / bitmap.height)
        val width = (bitmap.width * scale).toInt()
        val height = (bitmap.height * scale).toInt()
        canvas.drawBitmap(bitmap, null, Rect(x, y, x + width, y + height), null)
    }

    fun advance(height: Int) {
        y += height
    }
}

fun createReport(context: Context, repository: Repository, visitId: String): File {
    val visit = repository.visit(visitId)
    val indicators = repository.indicators()
    val answers = repository.answers(visitId)
    val document = PdfDocument()
    val out = Writer(document)

    out.text("BERITA ACARA PENDAMPINGAN SATUAN PENDIDIKAN", 14f, true)
    out.text("Sekolah: ${visit.schoolName}")
    out.text("NPSN: ${visit.npsn ?: "-"}")
    out.text("Tanggal: ${visit.date}")
    out.text("Tahap: ${visit.stage.replace('_', ' ')}")
    out.text("Pengawas: ${visit.supervisor} (NIP ${visit.supervisorNip?.ifBlank { null } ?: "-"})")

    visit.location?.let {
        out.text(String.format(Locale.US, "Lokasi: %.6f, %.6f (±%.0f m)", it.latitude, it.longitude, it.accuracy))
    }

    val followUps = repository.followUps(visit.schoolId, visitId)
    if (followUps.isNotEmpty()) {
        out.advance(8)
        out.text("Tindak lanjut kunjungan sebelumnya", 12f, true)
        followUps.forEach {
            out.text("${it.visitDate} · ${it.aspect} — ${it.status}", bold = true)
            out.text(it.recommendation)
        }
        out.advance(8)
    }

    val scores = indicators.mapNotNull { answers[it.id]?.score }
    val average = if (scores.isEmpty()) "-"
        else String.format(Locale("id"), "%.2f", scores.average())
    out.text("Indikator dinilai: ${scores.size} dari ${indicators.size}. Rata-rata skor: $average", bold = true)

    var group = ""
    indicators.forEach { item ->
        val answer = answers[item.id]
        out.space(70)
        if (item.group != group) {
            group = item.group
            out.advance(8)
            out.text(group, 12f, true)
        }
        out.text("${item.order}. ${item.aspect} — Skor: ${answer?.score ?: "-"}", bold = true)
        out.text(item.text, 9f)
        if (!answer?.note.isNullOrBlank()) out.text("Catatan: ${answer!!.note}")
        if (!answer?.recommendation.isNullOrBlank()) out.text("Rekomendasi: ${answer!!.recommendation}")
        repository.photos(visitId, item.id).chunked(2).forEach { row ->
            out.space(160)
            row.forEachIndexed { index, photo -> out.image(photo.path, MARGIN + index * 260, 250, 150) }
            out.advance(160)
        }
    }

    // Kedua tanda tangan selalu berada di halaman yang sama.
    out.space(160)
    out.advance(16)
    val signatures = repository.signatures(visitId).sortedBy { it.role != "kepala_sekolah" }
    signatures.forEachIndexed { index, signature ->
        out.image(signature.path, MARGIN + index * 280, 220, 80)
    }
    out.advance(84)
    signatures.forEach {
        val role = if (it.role == "pengawas") "Pengawas Sekolah" else "Kepala Sekolah"
        out.text("$role: ${it.name}")
    }
    out.finish()

    val folder = File(context.filesDir, "laporan").apply { mkdirs() }
    val file = File(folder, "berita-acara-$visitId.pdf")
    file.outputStream().use(document::writeTo)
    document.close()
    repository.recordReport(visitId, file.path)
    return file
}
