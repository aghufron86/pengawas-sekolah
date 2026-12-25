package id.pengawas.sekolah

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.pengawas.sekolah.data.Answer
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
    }
}
