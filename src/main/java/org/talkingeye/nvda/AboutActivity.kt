package org.talkingeye.nvda

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The About screen: what this app is, that this is a beta version, who made it, the license,
 * the version and the GitHub link. Written in English as the app's identity text.
 */
class AboutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePrefs.syncOnCreate(this)
        title = getString(R.string.about_title)

        val pad = SettingsControls.dp(this, 16)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        column.addView(heading(getString(R.string.about_app_name)))
        column.addView(detail(getString(R.string.about_beta)))
        column.addView(detail(getString(R.string.about_beta_note)))
        column.addView(paragraph(getString(R.string.about_description)))
        column.addView(paragraph(getString(R.string.about_creator)))
        column.addView(paragraph(getString(R.string.about_license)))

        val versionName = try {
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageInfo(packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            getString(R.string.about_version, info.versionName ?: "?", code)
        } catch (t: Throwable) {
            getString(R.string.about_version, "?", 0)
        }
        column.addView(paragraph(versionName))

        val source = TextView(this).apply {
            text = getString(R.string.about_source, GITHUB_URL)
            textSize = 18f
            isFocusable = true
            setPadding(0, SettingsControls.dp(this@AboutActivity, 4), 0, SettingsControls.dp(this@AboutActivity, 8))
            setTextIsSelectable(true)
            movementMethod = LinkMovementMethod.getInstance()
            autoLinkMask = android.text.util.Linkify.WEB_URLS
        }
        column.addView(source)

        val openButton = SettingsControls.actionButton(this, getString(R.string.about_open_github)) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
            } catch (missing: ActivityNotFoundException) {
                Toast.makeText(this, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
            }
        }
        column.addView(openButton)

        val close = SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() }
        column.addView(close)

        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun heading(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 26f
        isFocusable = true
        setPadding(0, 0, 0, SettingsControls.dp(this@AboutActivity, 4))
    }

    private fun detail(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        isFocusable = true
        setPadding(0, 0, 0, SettingsControls.dp(this@AboutActivity, 4))
    }

    private fun paragraph(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        isFocusable = true
        setPadding(0, SettingsControls.dp(this@AboutActivity, 6), 0, SettingsControls.dp(this@AboutActivity, 6))
    }

    companion object {
        const val GITHUB_URL = "https://github.com/muhammedmusthafarvedappal"
    }
}
