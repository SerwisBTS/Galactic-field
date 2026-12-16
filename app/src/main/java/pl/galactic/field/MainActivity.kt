package pl.galactic.field

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val ACTION_USB = "pl.galactic.field.USB_PERMISSION"
    private lateinit var gprog: Gprog
    private lateinit var db: Db
    private val io = Executors.newSingleThreadExecutor()

    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var code: EditText
    private lateinit var spModel: Spinner
    private lateinit var spBank: Spinner
    private lateinit var spBtn: Spinner
    private lateinit var spCh: Spinner
    private lateinit var search: EditText

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == ACTION_USB) {
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val dev: UsbDevice? = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                if (granted && dev != null) openDevice(dev)
                else log("Brak zgody na dostęp do GPROG.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        gprog = Gprog(this)
        db = Db(this)

        status = findViewById(R.id.status)
        logView = findViewById(R.id.log)
        code = findViewById(R.id.code)
        spModel = findViewById(R.id.spModel)
        spBank = findViewById(R.id.spBank)
        spBtn = findViewById(R.id.spBtn)
        spCh = findViewById(R.id.spCh)
        search = findViewById(R.id.search)

        spModel.adapter = adapter(Codes.MODELE.map { it.first })
        spBank.adapter = adapter((1..3).map { it.toString() })
        spBtn.adapter = adapter((1..12).map { it.toString() })
        spCh.adapter = adapter((1..4).map { it.toString() })

        findViewById<Button>(R.id.btnConnect).setOnClickListener { connect() }
        findViewById<Button>(R.id.btnSearch).setOnClickListener { doSearch() }
        findViewById<Button>(R.id.btnProgram).setOnClickListener { doProgram() }
        findViewById<Button>(R.id.btnSerial).setOnClickListener { doSerial() }

        val filter = IntentFilter(ACTION_USB)
        ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        log("Start. Podłącz GPROG przez przejściówkę OTG i kliknij „Połącz GPROG”.")
        // jeśli uruchomiono z podłączonym urządzeniem (USB_DEVICE_ATTACHED)
        intent?.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)?.let { tryDevice(it) }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(usbReceiver) } catch (_: Exception) {}
        gprog.close()
        io.shutdownNow()
    }

    private fun adapter(items: List<String>): ArrayAdapter<String> =
        ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)

    private fun connect() {
        val d = gprog.findDevice()
        if (d == null) {
            log("Nie znaleziono GPROG. Sprawdź przejściówkę OTG i wtyk programatora.")
            setStatus(false); return
        }
        tryDevice(d)
    }

    private fun tryDevice(d: UsbDevice) {
        if (gprog.hasPermission(d)) openDevice(d)
        else {
            log("Proszę o zgodę na dostęp do GPROG…")
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB).setPackage(packageName), flags)
            gprog.requestPermission(d, pi)
        }
    }

    private fun openDevice(d: UsbDevice) {
        val err = gprog.open(d)
        if (err == null) {
            log("Połączono z GPROG ✓")
            setStatus(true)
        } else {
            log("Błąd połączenia: $err")
            setStatus(false)
        }
    }

    private fun setStatus(ok: Boolean) {
        status.text = if (ok) "GPROG: połączony ✓" else "GPROG: niepodłączony"
    }

    private fun selected(sp: Spinner): Int = (sp.selectedItem as? String)?.toIntOrNull() ?: 1

    private fun doProgram() {
        if (!gprog.isOpen()) { log("Najpierw połącz GPROG."); return }
        val model = spModel.selectedItem as String
        val kod = code.text.toString().trim().uppercase(Locale.ROOT)
        if (kod.length != 4) { log("Kod musi mieć 4 znaki (np. 3358)."); return }
        val bank = selected(spBank); val btn = selected(spBtn); val ch = selected(spCh)
        log("Programuję: model=$model kod=$kod bank=$bank przycisk=$btn kanał=$ch …")
        val report = Codes.buildReport(model, kod, bank, btn, ch)
        io.execute {
            val r = gprog.programRaw(report)
            runOnUiThread { log((if (r.ok) "✓ " else "✗ ") + r.msg) }
        }
    }

    private fun doSerial() {
        if (!gprog.isOpen()) { log("Najpierw połącz GPROG."); return }
        log("Odczyt numeru — przytrzymaj dowolny przycisk w pilocie…")
        io.execute {
            val r = gprog.readSerialLoop()
            runOnUiThread { log((if (r.ok) "✓ " else "✗ ") + r.msg) }
        }
    }

    private fun doSearch() {
        val q = search.text.toString().trim()
        if (q.length < 2) { log("Wpisz co najmniej 2 znaki do wyszukania."); return }
        io.execute {
            val res = db.search(q)
            runOnUiThread {
                if (res.isEmpty()) { log("Brak wyników dla: $q"); return@runOnUiThread }
                val labels = res.map { "${it.nazwa}  —  kod ${it.kod} / bank ${it.bank} / przyc. ${it.przycisk} / kan. ${it.kanal}" }
                AlertDialog.Builder(this)
                    .setTitle("Wyniki (${res.size})")
                    .setItems(labels.toTypedArray()) { _, i -> fillFrom(res[i]) }
                    .setNegativeButton("Zamknij", null)
                    .show()
            }
        }
    }

    private fun fillFrom(o: Obiekt) {
        code.setText(o.kod.uppercase(Locale.ROOT))
        selectValue(spBank, o.bank); selectValue(spBtn, o.przycisk); selectValue(spCh, o.kanal)
        log("Wczytano z bazy: ${o.nazwa} (kod ${o.kod}, bank ${o.bank}, przyc. ${o.przycisk}, kan. ${o.kanal})")
    }

    private fun selectValue(sp: Spinner, value: Int) {
        for (i in 0 until sp.count) if ((sp.getItemAtPosition(i) as? String)?.toIntOrNull() == value) { sp.setSelection(i); return }
    }

    private val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private fun log(msg: String) {
        val line = "[${ts.format(Date())}] $msg"
        logView.append(line + "\n")
        try {
            File(getExternalFilesDir(null), "galactic_log.txt").appendText(line + "\n")
        } catch (_: Exception) {}
    }
}
