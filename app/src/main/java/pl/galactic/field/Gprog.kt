package pl.galactic.field

import android.app.PendingIntent
import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager

/**
 * Transport USB-HID do programatora GPROG (VID 0x04D8 / PID 0x003F) przez OTG.
 * Wysyłanie/odbiór 64-bajtowych ramek na interrupt OUT/IN — tak jak hidapi na Windows,
 * tylko bez bajtu Report ID (na łączu USB i tak go nie ma).
 */
class Gprog(private val ctx: Context) {
    val usb = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
    private var conn: UsbDeviceConnection? = null
    private var iface: UsbInterface? = null
    private var epIn: UsbEndpoint? = null
    private var epOut: UsbEndpoint? = null

    companion object {
        const val VID = 0x04D8
        const val PID = 0x003F
    }

    fun findDevice(): UsbDevice? =
        usb.deviceList.values.firstOrNull { it.vendorId == VID && it.productId == PID }

    fun hasPermission(d: UsbDevice): Boolean = usb.hasPermission(d)

    fun requestPermission(d: UsbDevice, pi: PendingIntent) = usb.requestPermission(d, pi)

    /** Otwiera urządzenie. Zwraca null gdy OK, albo opis błędu. */
    fun open(d: UsbDevice): String? {
        close()
        // znajdź interfejs HID (klasa 3) albo pierwszy z dwoma endpointami interrupt
        var chosen: UsbInterface? = null
        for (i in 0 until d.interfaceCount) {
            val itf = d.getInterface(i)
            if (itf.interfaceClass == UsbConstants.USB_CLASS_HID) { chosen = itf; break }
            if (chosen == null && itf.endpointCount >= 1) chosen = itf
        }
        val itf = chosen ?: return "Brak interfejsu w urządzeniu."
        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null
        for (e in 0 until itf.endpointCount) {
            val ep = itf.getEndpoint(e)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_INT || ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_IN && inEp == null) inEp = ep
                if (ep.direction == UsbConstants.USB_DIR_OUT && outEp == null) outEp = ep
            }
        }
        val c = usb.openDevice(d) ?: return "Nie udało się otworzyć urządzenia (openDevice)."
        if (!c.claimInterface(itf, true)) {
            c.close()
            return "Nie udało się przejąć interfejsu (claimInterface)."
        }
        if (inEp == null) {
            c.releaseInterface(itf); c.close()
            return "Brak endpointu IN w urządzeniu."
        }
        conn = c; iface = itf; epIn = inEp; epOut = outEp
        return null
    }

    fun isOpen(): Boolean = conn != null

    fun close() {
        try { iface?.let { conn?.releaseInterface(it) } } catch (_: Exception) {}
        try { conn?.close() } catch (_: Exception) {}
        conn = null; iface = null; epIn = null; epOut = null
    }

    /** Wysyła 64-bajtową ramkę na OUT (interrupt) albo przez controlTransfer SET_REPORT. */
    private fun writeReport(report: ByteArray): Boolean {
        val c = conn ?: return false
        val out = epOut
        if (out != null) {
            val n = c.bulkTransfer(out, report, report.size, 1000)
            return n >= 0
        }
        // brak OUT endpoint -> HID SET_REPORT (Output = 0x02) przez control
        val req = 0x21 // host->device, class, interface
        val n = c.controlTransfer(req, 0x09, 0x0200, iface?.id ?: 0, report, report.size, 1000)
        return n >= 0
    }

    private fun readFrame(timeoutMs: Int): ByteArray? {
        val c = conn ?: return null
        val inp = epIn ?: return null
        val buf = ByteArray(Codes.REPORT_LEN)
        val n = c.bulkTransfer(inp, buf, buf.size, timeoutMs)
        return if (n > 0) buf else null
    }

    data class Result(val ok: Boolean, val serial: Int?, val msg: String)

    /** Programuje (lub inny pakiet 0x80) i odpytuje status aż do crcok/serialu lub timeoutu. */
    fun programRaw(report: ByteArray, timeoutMs: Int = 4000): Result {
        if (conn == null) return Result(false, null, "GPROG niepodłączony")
        if (!writeReport(report)) return Result(false, null, "Błąd wysyłania pakietu")
        val poll = Codes.statusPoll()
        val t0 = System.currentTimeMillis()
        var serial: Int? = null
        var crcok = false
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            writeReport(poll)
            val f = readFrame(200)
            if (f != null && f.any { it.toInt() != 0 }) {
                if (Codes.hasCrcok(f)) crcok = true
                Codes.readSerial(f)?.let { serial = it }
                if (crcok && serial != null) break
            }
            try { Thread.sleep(10) } catch (_: InterruptedException) {}
        }
        return if (crcok || serial != null)
            Result(true, serial, "Zaprogramowano" + (serial?.let { ", nr seryjny: $it" } ?: ""))
        else
            Result(false, null, "Nie udało się zaprogramować — spróbuj ponownie")
    }

    /** Odczyt numeru seryjnego — operator trzyma przycisk w pilocie. */
    fun readSerialLoop(timeoutMs: Int = 8000): Result {
        if (conn == null) return Result(false, null, "GPROG niepodłączony")
        val poll = Codes.statusPoll()
        val t0 = System.currentTimeMillis()
        var serial: Int? = null
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            writeReport(poll)
            val f = readFrame(200)
            if (f != null && f.any { it.toInt() != 0 }) {
                Codes.readSerial(f)?.let { serial = it }
                if (serial != null) break
            }
            try { Thread.sleep(20) } catch (_: InterruptedException) {}
        }
        return if (serial != null) Result(true, serial, "Nr seryjny: $serial")
        else Result(false, null, "Nie odczytano numeru — przytrzymaj przycisk w pilocie i spróbuj ponownie")
    }
}
