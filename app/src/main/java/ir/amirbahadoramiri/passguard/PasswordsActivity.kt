package ir.amirbahadoramiri.passguard

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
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
import com.github.amirbahadoramiri.telegramdialog.TelegramCustomDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramInputDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramLoadingDialog
import com.github.amirbahadoramiri.telegramdialog.direction.DialogDirection
import com.github.amirbahadoramiri.telegramdialog.listeners.OnAlertListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnConfirmListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnCustomDialogListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnInputListener
import java.util.concurrent.Executors

class PasswordsActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var database: AppDatabase
    private lateinit var adapter: PasswordAdapter

    private lateinit var emptyView: LinearLayout
    private lateinit var statusAlert: TextView
    private lateinit var savedCount: TextView

    private var pendingPassphrase: String? = null
    private var loadingDialog: TelegramLoadingDialog? = null

    private val createBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passphrase = pendingPassphrase
        pendingPassphrase = null
        if (uri != null) exportTo(uri, passphrase)
    }

    private val openBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) prepareImport(uri)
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

        adapter = PasswordAdapter(::copyPassword, ::confirmDelete, ::editPassword)
        findViewById<RecyclerView>(R.id.passwordList).apply {
            layoutManager = LinearLayoutManager(this@PasswordsActivity)
            adapter = this@PasswordsActivity.adapter
        }

        findViewById<ImageButton>(R.id.backButton).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.exportButton).setOnClickListener {
            showExportChoice()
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
                Logger.error("PassGuard", "loading passwords failed", e)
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
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .setPositiveButtonBackgroundColor(themeColor(R.color.claude_danger))
            .setPositiveButtonTextColor(themeColor(R.color.claude_on_accent))
            .setPositiveButtonCornerRadius(10)
            .setNegativeButtonBackgroundColor(Color.TRANSPARENT)
            .setNegativeButtonTextColor(themeColor(R.color.claude_ink))
            .setNegativeButtonCornerRadius(10)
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

    private fun editPassword(entry: PasswordEntry) {
        val current = CryptoHelper.decrypt(entry.password)
        if (current.isEmpty()) {
            showError(getString(R.string.decrypt_failed))
            return
        }
        val dialog = TelegramCustomDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(R.string.edit_dialog_title))
            .setMessage("")
            .setCancelable(true)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .addEditText(getString(R.string.label_hint))
            .addEditText(getString(R.string.password_hint))
            .setEditTextValue(0, entry.label ?: "")
            .setEditTextValue(1, current)
            .setInputType(1, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
            .setEditTextColor(themeColor(R.color.claude_ink))
            .setEditTextHintColor(themeColor(R.color.claude_ink_muted))
            .setEditTextBackgroundColor(themeColor(R.color.claude_surface_warm))
            .addButton(getString(R.string.save))
            .addButton(getString(R.string.cancel))
            .setButtonTextColor(0, themeColor(R.color.claude_on_accent))
            .setButtonTextColor(1, themeColor(R.color.claude_ink))
            .setButtonBackgroundColor(0, themeColor(R.color.claude_coral))
            .setButtonBackgroundColor(1, Color.TRANSPARENT)
            .setButtonCornerRadius(10)
        dialog.setOnClickListener(object : OnCustomDialogListener {
            override fun onButtonClicked(buttonIndex: Int, buttonText: String, editTextValues: List<String>) {
                if (buttonIndex == 1) {
                    dialog.dismiss()
                    return
                }
                val password = editTextValues[1]
                if (password.isEmpty()) {
                    showError(getString(R.string.password_empty))
                    return
                }
                val label = editTextValues[0].trim().ifEmpty { getString(R.string.untitled) }
                dialog.dismiss()
                updatePassword(entry.id, label, password)
            }
        })
        dialog.show()
    }

    private fun updatePassword(id: Long, label: String, password: String) {
        executor.execute {
            try {
                database.passwordDao().updateEntry(id, label, CryptoHelper.encrypt(password))
                Logger.info("PassGuard", "password updated")
                runOnUiThread {
                    loadPasswords()
                    showStatus(getString(R.string.edited_toast))
                }
            } catch (e: Exception) {
                Logger.error("PassGuard", "updating password failed", e)
                runOnUiThread { showError(getString(R.string.edit_failed)) }
            }
        }
    }

    private fun deletePassword(entry: PasswordEntry) {
        executor.execute {
            try {
                database.passwordDao().delete(entry)
                Logger.info("PassGuard", "password deleted")
                runOnUiThread { loadPasswords() }
            } catch (e: Exception) {
                Logger.error("PassGuard", "deleting password failed", e)
            }
        }
    }

    private fun exportTo(uri: Uri, passphrase: String?) {
        val useLoading = passphrase != null
        if (useLoading) showLoading()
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
                Logger.info("PassGuard", "backup exported")
                runOnUiThread {
                    if (skipped > 0) {
                        showStatus(getString(R.string.exported_partial_toast, entries.size, skipped))
                    } else {
                        showStatus(getString(R.string.exported_toast))
                    }
                }
            } catch (e: Exception) {
                Logger.error("PassGuard", "export failed", e)
                runOnUiThread { showError(getString(R.string.export_failed)) }
            } finally {
                if (useLoading) runOnUiThread { hideLoading() }
            }
        }
    }

    private fun prepareImport(uri: Uri) {
        executor.execute {
            try {
                val json = contentResolver.openInputStream(uri)
                    ?.use { String(it.readBytes(), Charsets.UTF_8) }
                    ?: error("cannot open file")
                val needsPassphrase = Backup.requiresPassphrase(json)
                runOnUiThread {
                    if (needsPassphrase) {
                        askPassphrase(R.string.import_passphrase_title) { importJson(json, it) }
                    } else {
                        importJson(json, null)
                    }
                }
            } catch (e: Exception) {
                Logger.error("PassGuard", "import failed", e)
                runOnUiThread { showError(getString(R.string.import_failed)) }
            }
        }
    }

    private fun importJson(json: String, passphrase: String?) {
        val useLoading = passphrase != null
        if (useLoading) showLoading()
        executor.execute {
            try {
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
                Logger.info("PassGuard", "backup imported")
                runOnUiThread {
                    loadPasswords()
                    if (fresh.isEmpty()) {
                        showStatus(getString(R.string.imported_none))
                    } else {
                        showStatus(getString(R.string.imported_toast, fresh.size))
                    }
                }
            } catch (e: Exception) {
                Logger.error("PassGuard", "import failed", e)
                runOnUiThread { showError(getString(R.string.import_failed)) }
            } finally {
                if (useLoading) runOnUiThread { hideLoading() }
            }
        }
    }

    private fun showLoading() {
        loadingDialog?.dismiss()
        loadingDialog = TelegramLoadingDialog(this)
            .setCancelable(false)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .also { it.show() }
    }

    private fun hideLoading() {
        loadingDialog?.dismiss()
        loadingDialog = null
    }

    private fun showExportChoice() {
        val dialog = TelegramConfirmDialog(this, DialogDirection.RTL)
            .setTitle(getString(R.string.export_choice_title))
            .setMessage(getString(R.string.export_choice_message))
            .setPositiveButtonText(getString(R.string.export_choice_custom))
            .setNegativeButtonText(getString(R.string.export_choice_none))
            .setCancelable(true)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .setPositiveButtonBackgroundColor(themeColor(R.color.claude_coral))
            .setPositiveButtonTextColor(themeColor(R.color.claude_on_accent))
            .setPositiveButtonCornerRadius(10)
            .setNegativeButtonBackgroundColor(Color.TRANSPARENT)
            .setNegativeButtonTextColor(themeColor(R.color.claude_ink))
            .setNegativeButtonCornerRadius(10)
        dialog.setOnClickListener(object : OnConfirmListener {
            override fun onPositiveButtonClicked() {
                dialog.dismiss()
                askPassphrase(R.string.export_passphrase_title) { launchExport(it) }
            }

            override fun onNegativeButtonClicked() {
                dialog.dismiss()
                showExportNotice()
            }
        })
        dialog.show()
    }

    private fun launchExport(passphrase: String?) {
        pendingPassphrase = passphrase
        createBackup.launch("passguard-backup.json")
    }

    private fun askPassphrase(titleRes: Int, onConfirm: (String) -> Unit) {
        val dialog = TelegramInputDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(titleRes))
            .setMessage(getString(R.string.passphrase_message))
            .setEditTextHint(getString(R.string.passphrase_hint))
            .setPositiveButtonText(getString(R.string.ok))
            .setCancelable(true)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .setPositiveButtonBackgroundColor(themeColor(R.color.claude_coral))
            .setPositiveButtonTextColor(themeColor(R.color.claude_on_accent))
            .setPositiveButtonCornerRadius(10)
            .setEditTextColor(themeColor(R.color.claude_ink))
            .setEditTextHintColor(themeColor(R.color.claude_ink_muted))
            .setEditTextBackgroundColor(themeColor(R.color.claude_surface_warm))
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

    private fun showExportNotice() {
        val dialog = TelegramAlertDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(R.string.export_notice_title))
            .setMessage(getString(R.string.export_notice_message))
            .setPositiveButtonText(getString(R.string.export_notice_continue))
            .setCancelable(true)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .setPositiveButtonBackgroundColor(themeColor(R.color.claude_coral))
            .setPositiveButtonTextColor(themeColor(R.color.claude_on_accent))
            .setPositiveButtonCornerRadius(10)
        dialog.setOnClickListener(object : OnAlertListener {
            override fun onPositiveButtonClicked() {
                dialog.dismiss()
                launchExport(null)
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
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .setPositiveButtonBackgroundColor(themeColor(R.color.claude_coral))
            .setPositiveButtonTextColor(themeColor(R.color.claude_on_accent))
            .setPositiveButtonCornerRadius(10)
        dialog.setOnClickListener(object : OnAlertListener {
            override fun onPositiveButtonClicked() {
                dialog.dismiss()
            }
        })
        dialog.show()
    }

    private fun themeColor(resId: Int): Int = ContextCompat.getColor(this, resId)

    private fun showStatus(message: String) {
        statusAlert.setText(message)
        statusAlert.setBackgroundResource(R.drawable.bg_alert_success)
        statusAlert.setTextColor(themeColor(R.color.claude_success_ink))
        statusAlert.isVisible = true
        statusAlert.removeCallbacks(hideStatus)
        statusAlert.postDelayed(hideStatus, 2500)
    }

    override fun onDestroy() {
        hideLoading()
        statusAlert.removeCallbacks(hideStatus)
        executor.shutdown()
        super.onDestroy()
    }
}
