package org.talkingeye.nvda

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import org.talkingeye.nvda.settings.SettingsControls

/**
 * Opens an .nvda-addon file the user tapped in a file manager. The package is copied to the
 * app's cache, its manifest is read, and an NVDA-style dialog shows the details with Install,
 * About add-on and Cancel. Nothing is installed until Install is pressed.
 */
class AddonInstallActivity : AppCompatActivity() {

    private var target: java.io.File? = null
    private var manifest: JSONObject? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePrefs.syncOnCreate(this)
        title = getString(R.string.settings_install_confirm_title)
        try {
            if (!Python.isStarted()) Python.start(AndroidPlatform(this))
        } catch (t: Throwable) {
            toast(getString(R.string.settings_needs_reader))
            finish()
            return
        }
        val uri: Uri? = intent?.data
        if (uri == null) {
            finish()
            return
        }
        val file = java.io.File(cacheDir, "picked-addon.nvda-addon")
        val copied = try {
            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            true
        } catch (t: Throwable) {
            false
        }
        if (!copied) {
            toast(getString(R.string.settings_install_unreadable))
            finish()
            return
        }
        target = file
        val info = try {
            JSONObject(Python.getInstance().getModule("reader")
                .callAttr("read_manifest", file.absolutePath).toString())
        } catch (t: Throwable) {
            JSONObject().put("ok", false).put("error", "ERROR: " + t)
        }
        if (!info.optBoolean("ok", false)) {
            toast(info.optString("error", getString(R.string.settings_install_unreadable)))
            finish()
            return
        }
        manifest = info
        showDialog()
    }

    private fun showDialog() {
        val m = manifest ?: return
        val name = m.optString("name", "")
        val version = m.optString("version", "")
        val author = m.optString("author", "")
        val summary = m.optString("summary", "")
        val description = m.optString("description", "")
        val details = getString(
            R.string.settings_install_details,
            summary.ifBlank { name }, name, version, description, author,
        )
        val message = getString(R.string.settings_install_confirm_ask) + "\n\n" + details
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.settings_install_confirm_title)
            .setMessage(message)
            .setPositiveButton(R.string.settings_install_yes) { _, _ -> install() }
            .setNeutralButton(R.string.settings_install_about_addon, null)
            .setNegativeButton(R.string.settings_install_no) { _, _ -> finish() }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
                val about = getString(
                    R.string.settings_install_about_body,
                    summary.ifBlank { name }, name, version, author, description,
                )
                AlertDialog.Builder(this)
                    .setTitle(R.string.settings_install_about_addon)
                    .setMessage(about)
                    .setPositiveButton(R.string.settings_close, null)
                    .show()
            }
        }
        dialog.show()
    }

    private fun install() {
        val file = target ?: return
        val result = try {
            Python.getInstance().getModule("reader")
                .callAttr("install_addon", file.absolutePath).toString()
        } catch (t: Throwable) {
            "ERROR: " + t
        }
        if (result == "ok") {
            val note = try {
                Python.getInstance().getModule("reader")
                    .callAttr("get_addon_restart_note").toString()
            } catch (t: Throwable) {
                ""
            }
            toast(note.ifBlank { getString(R.string.settings_addon_enabled) })
        } else {
            toast(result)
        }
        finish()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }
}
