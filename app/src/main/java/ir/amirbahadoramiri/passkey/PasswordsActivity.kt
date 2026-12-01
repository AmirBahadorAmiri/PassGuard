package ir.amirbahadoramiri.passkey

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.amirbahadoramiri.logger.Logger
import com.github.amirbahadoramiri.telegramdialog.TelegramAlertDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramConfirmDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramInputDialog
import com.github.amirbahadoramiri.telegramdialog.direction.DialogDirection
import com.github.amirbahadoramiri.telegramdialog.listeners.OnAlertListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnConfirmListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnInputListener
import java.util.concurrent.Executors

class PasswordsActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var database: AppDatabase
    private lateinit var adapter: PasswordAdapter

    private lateinit var emptyView: LinearLayout
    private lateinit var statusAlert: TextView
    private lateinit var savedCount: TextView

    private var pendingPassphrase = ""

    private val createBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passphrase = pendingPassphrase
        pendingPassphrase = ""
        if (uri != null && passphrase.isNotEmpty()) exportTo(uri, passphrase)
    }

    private val openBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            askPassphrase(R.string.import_passphrase_title) { importFrom(uri, it) }
        }
    }

    private val hideStatus = Runnable { statusAlert.isVisible = false }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()
        setContentView(R.layout.activity_passwords)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.passwordsRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        database = AppDatabase.get(this)

        emptyView = findViewById(R.id.emptyView)
        statusAlert = findViewById(R.id.statusAlert)
        savedCount = findViewById(R.id.savedCount)

        adapter = PasswordAdapter(::copyPassword, ::confirmDelete)
        findViewById<RecyclerView>(R.id.passwordList).apply {
            layoutManager = LinearLayoutManager(this@PasswordsActivity)
            adapter = this@PasswordsActivity.adapter
        }

        findViewById<ImageButton>(R.id.backButton).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.exportButton).setOnClickListener {
            askPassphrase(R.string.export_passphrase_title) { passphrase ->
                pendingPassphrase = passphrase
                createBackup.launch("passkey-backup.json")
            }
        }
        findViewById<ImageButton>(R.id.importButton).setOnClickListener {
            openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
        }
    }

    override fun onStart() {
        super.onStart()
        requireUnlock()
    }

    override fun onResume() {
        super.onResume()
        loadPasswords()
    }

    private fun loadPasswords() {
        executor.execute {
            try {
                val entries = database.passwordDao().getAll()
                runOnUiThread {
                    adapter.submit(entries)
                    emptyView.isVisible = entries.isEmpty()
                    savedCount.isVisible = entries.isNotEmpty()
                    savedCount.text = entries.size.toString()
                }
            } catch (e: Exception) {
                Logger.error("PassKey", "loading passwords failed", e)
            }
        }
    }

    private fun copyPassword(entry: PasswordEntry) {
        val plain = CryptoHelper.decrypt(entry.password)
        if (plain.isEmpty()) {
            showError(getString(R.string.decrypt_failed))
            return
        }
        copySensitiveText(plain)
        showStatus(getString(R.string.copied_toast))
    }

    private fun confirmDelete(entry: PasswordEntry) {
        val dialog = TelegramConfirmDialog(this, DialogDirection.RTL)
            .setTitle(getString(R.string.delete_dialog_title))
            .setMessage(getString(R.string.delete_dialog_message))
            .setPositiveButtonText(getString(R.string.delete))
            .setNegativeButtonText(getString(R.string.cancel))
            .setCancelable(true)
            .setCardRadius(12)
            .setCardBackgroundColor(chakra(R.color.chakra_bg_panel))
            .setTitleTextColor(chakra(R.color.chakra_fg))
            .setMessageTextColor(chakra(R.color.chakra_fg_muted))
            .setPositiveButtonBackgroundColor(chakra(R.color.chakra_red_solid))
            .setPositiveButtonTextColor(chakra(R.color.chakra_on_solid))
            .setPositiveButtonCornerRadius(8)
            .setNegativeButtonBackgroundColor(Color.TRANSPARENT)
            .setNegativeButtonTextColor(chakra(R.color.chakra_fg))
            .setNegativeButtonCornerRadius(8)
        dialog.setOnClickListener(object : OnConfirmListener {
            override fun onPositiveButtonClicked() {
                dialog.dismiss()
                deletePassword(entry)
            }

            override fun onNegativeButtonClicked() {
                dialog.dismiss()
            }
        })
        dialog.show()
    }

    private fun deletePassword(entry: PasswordEntry) {
        executor.execute {
            try {
                database.passwordDao().delete(entry)
                Logger.info("PassKey", "password deleted")
                runOnUiThread { loadPasswords() }
            } catch (e: Exception) {
                Logger.error("PassKey", "deleting password failed", e)
            }
        }
    }

    private fun exportTo(uri: Uri, passphrase: String) {
        executor.execute {
            try {
                var skipped = 0
                val entries = database.passwordDao().getAll().mapNotNull {
                    val plain = CryptoHelper.decrypt(it.password)
                    if (plain.isEmpty()) {
                        skipped++
                        null
                    } else {
                        Backup.Entry(it.label ?: "", plain, it.createdAt)
                    }
                }
                val json = Backup.encrypt(entries, passphrase)
                val out = contentResolver.openOutputStream(uri) ?: error("cannot open file")
                out.use { it.write(json.toByteArray()) }
                Logger.info("PassKey", "backup exported")
                runOnUiThread {
                    if (skipped > 0) {
                        showStatus(getString(R.string.exported_partial_toast, entries.size, skipped))
                    } else {
                        showStatus(getString(R.string.exported_toast))
                    }
                }
            } catch (e: Exception) {
                Logger.error("PassKey", "export failed", e)
                runOnUiThread { showError(getString(R.string.export_failed)) }
            }
        }
    }

    private fun importFrom(uri: Uri, passphrase: String) {
        executor.execute {
            try {
                val json = contentResolver.openInputStream(uri)
                    ?.use { String(it.readBytes(), Charsets.UTF_8) }
                    ?: error("cannot open file")
                val items = Backup.decrypt(json, passphrase)
                val dao = database.passwordDao()
                val seen = dao.getAll().map { it.label to it.createdAt }.toMutableSet()
                val fresh = items.mapNotNull {
                    val label = it.label.ifEmpty { getString(R.string.untitled) }
                    if (!seen.add(label to it.createdAt)) return@mapNotNull null
                    PasswordEntry().apply {
                        this.label = label
                        password = CryptoHelper.encrypt(it.password)
                        createdAt = it.createdAt
                    }
                }
                database.runInTransaction { dao.insertAll(fresh) }
                Logger.info("PassKey", "backup imported")
                runOnUiThread {
                    loadPasswords()
                    if (fresh.isEmpty()) {
                        showStatus(getString(R.string.imported_none))
                    } else {
                        showStatus(getString(R.string.imported_toast, fresh.size))
                    }
                }
            } catch (e: Exception) {
                Logger.error("PassKey", "import failed", e)
                runOnUiThread { showError(getString(R.string.import_failed)) }
            }
        }
    }

    private fun askPassphrase(titleRes: Int, onConfirm: (String) -> Unit) {
        val dialog = TelegramInputDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(titleRes))
            .setMessage(getString(R.string.passphrase_message))
            .setEditTextHint(getString(R.string.passphrase_hint))
            .setPositiveButtonText(getString(R.string.ok))
            .setCancelable(true)
            .setCardRadius(12)
            .setCardBackgroundColor(chakra(R.color.chakra_bg_panel))
            .setTitleTextColor(chakra(R.color.chakra_fg))
            .setMessageTextColor(chakra(R.color.chakra_fg_muted))
            .setPositiveButtonBackgroundColor(chakra(R.color.chakra_teal_solid))
            .setPositiveButtonTextColor(chakra(R.color.chakra_on_solid))
            .setPositiveButtonCornerRadius(8)
            .setEditTextColor(chakra(R.color.chakra_fg))
            .setEditTextHintColor(chakra(R.color.chakra_fg_subtle))
            .setEditTextBackgroundColor(chakra(R.color.chakra_bg_muted))
        dialog.setOnClickListener(object : OnInputListener {
            override fun onPositiveButtonClicked(value: String) {
                dialog.dismiss()
                val passphrase = value.trim()
                if (passphrase.length < 8) {
                    showError(getString(R.string.passphrase_short))
                    return
                }
                onConfirm(passphrase)
            }
        })
        dialog.show()
    }

    private fun showError(message: String) {
        val dialog = TelegramAlertDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(R.string.app_name))
            .setMessage(message)
            .setPositiveButtonText(getString(R.string.ok))
            .setCancelable(true)
            .setCardRadius(12)
            .setCardBackgroundColor(chakra(R.color.chakra_bg_panel))
            .setTitleTextColor(chakra(R.color.chakra_fg))
            .setMessageTextColor(chakra(R.color.chakra_fg_muted))
            .setPositiveButtonBackgroundColor(chakra(R.color.chakra_teal_solid))
            .setPositiveButtonTextColor(chakra(R.color.chakra_on_solid))
            .setPositiveButtonCornerRadius(8)
        dialog.setOnClickListener(object : OnAlertListener {
            override fun onPositiveButtonClicked() {
                dialog.dismiss()
            }
        })
        dialog.show()
    }

    private fun chakra(resId: Int): Int = ContextCompat.getColor(this, resId)

    private fun showStatus(message: String) {
        statusAlert.setText(message)
        statusAlert.setBackgroundResource(R.drawable.bg_alert_success)
        statusAlert.setTextColor(chakra(R.color.chakra_green_fg))
        statusAlert.isVisible = true
        statusAlert.removeCallbacks(hideStatus)
        statusAlert.postDelayed(hideStatus, 2500)
    }

    override fun onDestroy() {
        statusAlert.removeCallbacks(hideStatus)
        executor.shutdown()
        super.onDestroy()
    }
}
