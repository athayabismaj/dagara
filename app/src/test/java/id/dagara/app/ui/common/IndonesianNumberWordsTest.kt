package id.dagara.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class IndonesianNumberWordsTest {

    @Test
    fun convertsZeroTeensHundredsThousandsMillionsBillions() {
        assertEquals("nol", IndonesianNumberWords.toWords(0))
        assertEquals("Nol Rupiah", IndonesianNumberWords.terbilangRupiah(0))

        assertEquals("sebelas", IndonesianNumberWords.toWords(11))
        assertEquals("dua belas", IndonesianNumberWords.toWords(12))
        assertEquals("sembilan belas", IndonesianNumberWords.toWords(19))

        assertEquals("seratus", IndonesianNumberWords.toWords(100))
        assertEquals("seratus lima puluh", IndonesianNumberWords.toWords(150))

        assertEquals("seribu", IndonesianNumberWords.toWords(1_000))
        assertEquals("seribu lima ratus", IndonesianNumberWords.toWords(1_500))
        assertEquals("dua ribu tiga ratus empat puluh lima", IndonesianNumberWords.toWords(2_345))

        assertEquals("satu juta", IndonesianNumberWords.toWords(1_000_000))
        assertEquals(
            "dua juta lima ratus ribu",
            IndonesianNumberWords.toWords(2_500_000),
        )
        assertEquals(
            "tiga miliar seribu rupiah".removeSuffix(" rupiah"),
            IndonesianNumberWords.toWords(3_000_001_000L),
        )
        assertEquals("Minus Seribu Rupiah", IndonesianNumberWords.terbilangRupiah(-1_000))
    }
}
