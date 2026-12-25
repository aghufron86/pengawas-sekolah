package id.pengawas.sekolah

import id.pengawas.sekolah.data.splitSql
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class SqlSplitterTest {
    @Test
    fun semicolonInsideTextDoesNotSplit() {
        assertEquals(
            listOf("INSERT INTO t VALUES ('a; b -- c')", "SELECT 1"),
            splitSql("-- komentar; x\nINSERT INTO t VALUES ('a; b -- c');\nSELECT 1;"),
        )
    }

    @Test
    fun seedHasOneInstrumentAndAllIndicators() {
        val statements = splitSql(File("../../database/seed.sql").readText())
        assertEquals(1 + 22, statements.size)
    }
}
