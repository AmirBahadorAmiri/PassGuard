package ir.amirbahadoramiri.passguard

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.amirbahadoramiri.logger.Logger
import com.github.amirbahadoramiri.telegramdialog.TelegramAlertDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramCustomDialog
import com.github.amirbahadoramiri.telegramdialog.TelegramInputDialog
import com.github.amirbahadoramiri.telegramdialog.direction.DialogDirection
import com.github.amirbahadoramiri.telegramdialog.listeners.OnAlertListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnCustomDialogListener
import com.github.amirbahadoramiri.telegramdialog.listeners.OnInputListener
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.slider.Slider
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var database: AppDatabase

    private lateinit var generatedPassword: TextView
    private lateinit var generatedEye: ImageButton
    private lateinit var lengthValue: TextView
    private lateinit var lengthSlider: Slider
    private lateinit var statusAlert: TextView
    private lateinit var optionChips: List<Chip>

    private var currentPassword = ""
    private var generatedVisible = true
    private var typing: Runnable? = null
    private var themeToggleBusy = false

    private val hideStatus = Runnable { statusAlert.isVisible = false }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        database = AppDatabase.get(this)

        generatedPassword = findViewById(R.id.generatedPassword)
        generatedEye = findViewById(R.id.generatedEye)
        lengthValue = findViewById(R.id.lengthValue)
        lengthSlider = findViewById(R.id.lengthSlider)
        statusAlert = findViewById(R.id.statusAlert)
        optionChips = listOf(
            findViewById(R.id.chipUpper),
            findViewById(R.id.chipLower),
            findViewById(R.id.chipDigits),
            findViewById(R.id.chipSymbols)
        )

        findViewById<MaterialButton>(R.id.generateButton).setOnClickListener {
            generatePassword(animate = true)
        }
        findViewById<MaterialButton>(R.id.saveButton).setOnClickListener { askToSave() }
        findViewById<MaterialButton>(R.id.openSavedButton).setOnClickListener {
            startActivity(Intent(this, PasswordsActivity::class.java))
        }
        findViewById<ImageButton>(R.id.customPasswordButton).setOnClickListener {
            showCustomPasswordDialog()
        }
        generatedEye.setOnClickListener {
            cancelTyping()
            generatedVisible = !generatedVisible
            renderGenerated()
        }
        findViewById<ImageButton>(R.id.generatedCopy).setOnClickListener {
            copyToClipboard(currentPassword)
        }

        optionChips.forEach { chip ->
            chip.setOnClickListener {
                if (optionChips.none { it.isChecked }) {
                    chip.isChecked = true
                    showStatus(getString(R.string.options_empty))
                }
                generatePassword(animate = true)
            }
        }

        lengthSlider.addOnChangeListener { _, value, _ ->
            lengthValue.text = getString(R.string.length_value, value.toInt())
        }
        lengthSlider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) = Unit

            override fun onStopTrackingTouch(slider: Slider) {
                generatePassword(animate = true)
            }
        })
        lengthValue.text = getString(R.string.length_value, lengthSlider.value.toInt())

        generatePassword()
        setupThemeToggle()
        ThemeManager.playPendingReveal(window.decorView as ViewGroup)
    }

    private fun setupThemeToggle() {
        val button = findViewById<View>(R.id.themeToggleButton)
        val sun = findViewById<ImageView>(R.id.themeSun)
        val moon = findViewById<ImageView>(R.id.themeMoon)
        val night = ThemeManager.isNight(this)
        sun.visibility = if (night) View.GONE else View.VISIBLE
        moon.visibility = if (night) View.VISIBLE else View.GONE
        button.contentDescription = getString(
            if (night) R.string.switch_to_day else R.string.switch_to_night
        )
        button.setOnClickListener {
            if (themeToggleBusy) return@setOnClickListener
            themeToggleBusy = true
            val goingNight = !ThemeManager.isNight(this)
            val outgoing = if (goingNight) sun else moon
            val incoming = if (goingNight) moon else sun
            outgoing.animate()
                .alpha(0f)
                .scaleX(0.4f)
                .scaleY(0.4f)
                .rotation(if (goingNight) -100f else 100f)
                .setDuration(180L)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction {
                    outgoing.visibility = View.GONE
                    outgoing.alpha = 1f
                    outgoing.scaleX = 1f
                    outgoing.scaleY = 1f
                    outgoing.rotation = 0f
                }
                .start()
            incoming.visibility = View.VISIBLE
            incoming.alpha = 0f
            incoming.scaleX = 0.4f
            incoming.scaleY = 0.4f
            incoming.rotation = if (goingNight) 100f else -100f
            incoming.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .rotation(0f)
                .setStartDelay(70L)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            button.animate()
                .scaleX(0.9f)
                .scaleY(0.9f)
                .setDuration(110L)
                .withEndAction {
                    button.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(240L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                .start()
            button.contentDescription = getString(
                if (goingNight) R.string.switch_to_day else R.string.switch_to_night
            )
            button.postDelayed({
                ThemeManager.prepareReveal(this, window.decorView, button, goingNight)
                ThemeManager.applyMode(this)
            }, 360L)
        }
    }

    private fun generatePassword(animate: Boolean = false) {
        val next = PasswordGenerator.generate(lengthSlider.value.toInt(), options())
        Logger.debug("PassGuard", "new password generated")
        if (!animate) {
            applyPassword(next)
        } else {
            typePassword(next)
        }
    }

    private fun applyPassword(password: String) {
        cancelTyping()
        currentPassword = password
        generatedVisible = true
        renderGenerated()
    }

    private fun typePassword(password: String) {
        cancelTyping()
        currentPassword = password
        generatedVisible = true
        renderGenerated()
        generatedPassword.text = ""
        val step = (TYPING_DURATION_MS / password.length).coerceAtLeast(8L)
        var index = 0
        val runnable = object : Runnable {
            override fun run() {
                index++
                generatedPassword.text = password.substring(0, index)
                if (index < password.length) {
                    generatedPassword.postDelayed(this, step)
                } else {
                    typing = null
                }
            }
        }
        typing = runnable
        generatedPassword.postDelayed(runnable, step)
    }

    private fun cancelTyping() {
        typing?.let { generatedPassword.removeCallbacks(it) }
        typing = null
    }

    private fun options() = PasswordGenerator.Options(
        upper = optionChips[0].isChecked,
        lower = optionChips[1].isChecked,
        digits = optionChips[2].isChecked,
        symbols = optionChips[3].isChecked
    )

    private fun renderGenerated() {
        generatedPassword.text = if (generatedVisible) currentPassword else MASK
        generatedEye.setImageResource(
            if (generatedVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility
        )
        generatedEye.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (generatedVisible) R.color.claude_coral else R.color.claude_code_muted
            )
        )
        generatedEye.contentDescription = getString(
            if (generatedVisible) R.string.hide_password else R.string.show_password
        )
    }

    private fun askToSave() {
        val dialog = TelegramInputDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(R.string.save_dialog_title))
            .setMessage(getString(R.string.save_dialog_message))
            .setEditTextHint(getString(R.string.label_hint))
            .setPositiveButtonText(getString(R.string.save))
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
                val label = value.trim().ifEmpty { getString(R.string.untitled) }
                savePassword(label, currentPassword)
            }
        })
        dialog.show()
    }

    private fun showCustomPasswordDialog() {
        val dialog = TelegramCustomDialog(this)
            .setDirection(DialogDirection.RTL)
            .setTitle(getString(R.string.add_custom_password))
            .setMessage("")
            .setCancelable(true)
            .setCardRadius(16)
            .setCardBackgroundColor(themeColor(R.color.claude_surface))
            .setTitleTextColor(themeColor(R.color.claude_ink))
            .setMessageTextColor(themeColor(R.color.claude_ink_secondary))
            .addEditText(getString(R.string.label_hint))
            .addEditText(getString(R.string.password_hint))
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
                savePassword(label, password)
            }
        })
        dialog.show()
    }

    private fun savePassword(label: String, password: String) {
        val entry = PasswordEntry().apply {
            this.label = label
            this.password = CryptoHelper.encrypt(password)
            createdAt = System.currentTimeMillis()
        }
        executor.execute {
            try {
                database.passwordDao().insert(entry)
                Logger.info("PassGuard", "password saved")
                runOnUiThread { showStatus(getString(R.string.saved_toast)) }
            } catch (e: Exception) {
                Logger.error("PassGuard", "saving password failed", e)
                runOnUiThread { showError(getString(R.string.save_failed)) }
            }
        }
    }

    private fun copyToClipboard(plain: String) {
        copySensitiveText(plain)
        showStatus(getString(R.string.copied_toast))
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

    override fun onStart() {
        super.onStart()
        requireUnlock()
    }

    override fun onDestroy() {
        cancelTyping()
        statusAlert.removeCallbacks(hideStatus)
        executor.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val MASK = "••••••••••••"
        const val TYPING_DURATION_MS = 600L
    }
}
