package lib.search

import org.junit.Assert.assertEquals
import org.junit.Test

class IndexPlanTest {

    @Test
    fun readsNewAndChangedFilesAndForgetsTheGoneOnes() {
        val indexed = mapOf("/a.docx" to Stamp(10, 100), "/b.pdf" to Stamp(20, 200), "/c.txt" to Stamp(30, 300))
        val onDevice = listOf(
            FileOnDevice("/a.docx", Stamp(10, 100)),
            FileOnDevice("/b.pdf", Stamp(25, 200)),
            FileOnDevice("/d.xlsx", Stamp(40, 400))
        )
        val plan = IndexPlan.of(indexed, onDevice)
        assertEquals(listOf("/b.pdf", "/d.xlsx"), plan.toRead.map { it.path })
        assertEquals(listOf("/c.txt"), plan.toForget)
    }

    @Test
    fun knowsWhichFilesItCanRead() {
        assertEquals(Kind.DOCX, Kind.of("Informe.DOCX"))
        assertEquals(Kind.ODF, Kind.of("notas.odt"))
        assertEquals(Kind.TEXT, Kind.of("datos.csv"))
        assertEquals(Kind.PDF, Kind.of("escaneo.pdf"))
        assertEquals(Kind.PICTURE, Kind.of("foto.jpeg"))
        assertEquals(null, Kind.of("video.mp4"))
        assertEquals(null, Kind.of("viejo.doc"))
    }

    @Test
    fun leavesOutHiddenAndSystemFolders() {
        assertEquals(false, IndexPlan.entersFolder(".thumbnails"))
        assertEquals(false, IndexPlan.entersFolder("Android"))
        assertEquals(true, IndexPlan.entersFolder("Facturas 2026"))
    }
}
