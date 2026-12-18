package pl.galactic.field

/**
 * Budowanie ramki HID GPROG — port 1:1 z gprog.py (potwierdzony zrzutem USB).
 */
object Codes {
    const val REPORT_LEN = 64
    const val CMD_PROGRAM = 0x80
    const val CMD_STATUS = 0x81

    // model -> liczba przycisków, packet_len
    val MODELE: List<Pair<String, Int>> = listOf(
        "Neon Galactic" to 16,
        "Neo1 Galactic" to 16,
        "Neo2 Galactic" to 16,
        "Art Galactic" to 16,
        "Easykey Galactic" to 16,
        "Mix Galactic" to 28,
    )

    fun plenFor(model: String): Int =
        MODELE.firstOrNull { it.first == model }?.second ?: 16

    /** '3358' -> (0x33,0x58); niepoprawny/nieaktywny -> (0xFF,0xFF). */
    fun codeToBytes(code: String?): Pair<Int, Int> {
        val c = (code ?: "").trim()
        return try {
            if (c.length != 4) throw NumberFormatException()
            Pair(c.substring(0, 2).toInt(16), c.substring(2, 4).toInt(16))
        } catch (e: Exception) {
            Pair(0xFF, 0xFF)
        }
    }

    /**
     * Jeden obiekt na swoim banku. Układ jak w gprog.py:
     *  [5+slot]           = maska przycisków banku
     *  [8+slot*4..+1]     = kod banku (2B), nieaktywny FFFF
     *  [8+slot*4+2..+3]   = maska kanałów (LE)
     */
    fun buildReport(model: String, kod: String?, bank: Int, przycisk: Int, kanal: Int): ByteArray {
        val plen = plenFor(model)
        val buf = ByteArray(REPORT_LEN)
        buf[0] = CMD_PROGRAM.toByte()
        buf[2] = plen.toByte()
        buf[3] = plen.toByte()
        buf[4] = 0x01
        for (slot in 0..2) {
            val off = 8 + slot * 4
            buf[off] = 0xFF.toByte()
            buf[off + 1] = 0xFF.toByte()
        }
        val slot = (bank - 1).coerceIn(0, 2)
        val off = 8 + slot * 4
        val (hi, lo) = codeToBytes(kod)
        buf[off] = hi.toByte()
        buf[off + 1] = lo.toByte()
        val cmask = if (kanal >= 1) (1 shl (kanal - 1)) else 0
        buf[5 + slot] = (buf[5 + slot].toInt() or (cmask and 0xFF)).toByte()
        val bmask = (if (przycisk >= 1) (1 shl (4 * (przycisk - 1))) else 0) and 0xFFFF
        buf[off + 2] = (bmask and 0xFF).toByte()
        buf[off + 3] = ((bmask shr 8) and 0xFF).toByte()
        return buf
    }

    /** Jedna pozycja do zaprogramowania: bank + kod + przycisk + kanał. */
    data class Pozycja(val bank: Int, val kod: String, val przycisk: Int, val kanal: Int)

    /**
     * Ramka z wieloma bankami naraz (max 3, po jednym kodzie na bank) — jak w wersji PC.
     */
    fun buildReportMulti(model: String, pozycje: List<Pozycja>): ByteArray {
        val plen = plenFor(model)
        val buf = ByteArray(REPORT_LEN)
        buf[0] = CMD_PROGRAM.toByte()
        buf[2] = plen.toByte()
        buf[3] = plen.toByte()
        buf[4] = 0x01
        for (slot in 0..2) {
            val off = 8 + slot * 4
            buf[off] = 0xFF.toByte()
            buf[off + 1] = 0xFF.toByte()
        }
        for (p in pozycje) {
            val slot = (p.bank - 1).coerceIn(0, 2)
            val off = 8 + slot * 4
            val (hi, lo) = codeToBytes(p.kod)
            buf[off] = hi.toByte()
            buf[off + 1] = lo.toByte()
            // KANAŁ -> nagłówek [5+slot], bit na kanał (kanał 1 = 0x01)
            val cmask = if (p.kanal >= 1) (1 shl (p.kanal - 1)) else 0
            buf[5 + slot] = (buf[5 + slot].toInt() or (cmask and 0xFF)).toByte()
            // PRZYCISK -> pole banku [off+2..3], PÓŁBAJT na przycisk: n -> 1<<(4*(n-1)), 16-bit LE
            val bmask = (if (p.przycisk >= 1) (1 shl (4 * (p.przycisk - 1))) else 0) and 0xFFFF
            buf[off + 2] = (bmask and 0xFF).toByte()
            buf[off + 3] = ((bmask shr 8) and 0xFF).toByte()
        }
        return buf
    }

    /** Numer seryjny = 3 bajty (24-bit) LE w [6..8] ramki statusu 0x81. */
    fun readSerial(frame: ByteArray): Int? {
        if (frame.size >= 9 && (frame[0].toInt() and 0xFF) == CMD_STATUS) {
            val v = (frame[6].toInt() and 0xFF) or
                    ((frame[7].toInt() and 0xFF) shl 8) or
                    ((frame[8].toInt() and 0xFF) shl 16)
            if (v in 1 until 0xFFFFFF) return v
        }
        return null
    }

    private val CRCOK = "crcok".toByteArray(Charsets.US_ASCII)

    fun hasCrcok(frame: ByteArray): Boolean {
        if (frame.size < CRCOK.size) return false
        outer@ for (i in 0..frame.size - CRCOK.size) {
            for (j in CRCOK.indices) if (frame[i + j] != CRCOK[j]) continue@outer
            return true
        }
        return false
    }

    fun statusPoll(): ByteArray {
        val b = ByteArray(REPORT_LEN) { 0xFF.toByte() }
        b[0] = CMD_STATUS.toByte()
        return b
    }
}
