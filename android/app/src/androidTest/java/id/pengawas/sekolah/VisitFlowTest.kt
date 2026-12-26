package id.pengawas.sekolah

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.pengawas.sekolah.backup.restoreBackup
import id.pengawas.sekolah.backup.writeBackup
import id.pengawas.sekolah.data.Answer
import id.pengawas.sekolah.data.Location
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.data.Signature
import id.pengawas.sekolah.pdf.createReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VisitFlowTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun picture(folder: String): String {
        val file = newFile(context, folder, "png")
        file.outputStream().use {
            Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return file.path
    }

    @Test
    fun visitFromFillingToLockedPdf() {
        context.deleteDatabase("pengawas.db")
        val repository = Repository(context)
        repository.saveSupervisor("Pengawas Contoh", "")
        assertTrue(repository.addSchool("SD Contoh", "00000000", "Kepala Contoh"))
        val visit = repository.createVisit(repository.schools().single().id, "memetakan")
        val indicators = repository.indicators()
        assertEquals(22, indicators.size)

        indicators.forEach {
            repository.saveAnswer(visit, it.id, Answer(3, "Catatan panjang. ".repeat(20), "Lanjutkan"))
        }
        // Teks yang lebih tinggi dari satu halaman tidak boleh membuat proses macet.
        repository.saveAnswer(visit, indicators[0].id, Answer(2, "baris\n".repeat(200), ""))
        repeat(3) { repository.addPhoto(visit, indicators[1].id, picture("foto")) }
        assertEquals(3, repository.photos(visit, indicators[1].id).size)

        repository.finalizeVisit(
            visit,
            listOf(
                Signature("pengawas", "Pengawas Contoh", picture("ttd")),
                Signature("kepala_sekolah", "Kepala Contoh", picture("ttd")),
            ),
        )
        assertTrue(repository.visit(visit).final)
        assertThrows(IllegalStateException::class.java) {
            repository.saveAnswer(visit, indicators[0].id, Answer(1))
        }

        val file: File = createReport(context, repository, visit)
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use {
            assertTrue(it.pageCount > 3)
        }
        shareUri(context, file) // FileProvider harus mengenali folder laporan.

        // Kunjungan berikutnya: semua rekomendasi lama muncul untuk dicek.
        val school = repository.schools().single().id
        val second = repository.createVisit(school, "mengevaluasi")
        val open = repository.followUps(school, second)
        assertEquals(21, open.size) // indikator pertama tanpa rekomendasi
        repository.saveLocation(second, Location(-6.2, 106.6, 8.0))
        repository.saveFollowUp(second, open[0].answerId, "proses")
        repository.saveFollowUp(second, open[0].answerId, "selesai")
        repository.saveFollowUp(second, open[1].answerId, "proses")
        // Selama masih draf, yang ditandai selesai tetap terlihat dan belum dianggap ditutup.
        assertEquals(21, repository.followUps(school, second).size)
        assertEquals(21, repository.followUps(school).size)
        repository.finalizeVisit(
            second,
            listOf(
                Signature("pengawas", "Pengawas Contoh", picture("ttd")),
                Signature("kepala_sekolah", "Kepala Contoh", picture("ttd")),
            ),
        )
        assertEquals(20, repository.followUps(school).size)
        assertEquals(2, repository.followUps(school, second).size)
        assertEquals(8.0, repository.visit(second).location!!.accuracy, 0.0)
        assertTrue(createReport(context, repository, second).length() > 0)

        // Cadangkan, hapus semua data, lalu pulihkan.
        val zip = File(context.cacheDir, "uji.zip")
        repository.close()
        writeBackup(context, zip)
        context.deleteDatabase("pengawas.db")
        File(context.filesDir, "foto").deleteRecursively()
        File(context.filesDir, "ttd").deleteRecursively()
        restoreBackup(context, zip)
        val restored = Repository(context)
        assertEquals(2, restored.visits(school).size)
        val photos = restored.photos(visit, indicators[1].id)
        assertEquals(3, photos.size)
        assertTrue(photos.all { File(it.path).isFile })
        assertTrue(restored.signatures(second).all { File(it.path).isFile })

        // File rusak tidak boleh menghapus data yang ada.
        val broken = File(context.cacheDir, "rusak.zip").apply { writeText("bukan zip") }
        restored.close()
        assertThrows(IllegalArgumentException::class.java) { restoreBackup(context, broken) }
        assertEquals(2, Repository(context).visits(school).size)
    }
}
