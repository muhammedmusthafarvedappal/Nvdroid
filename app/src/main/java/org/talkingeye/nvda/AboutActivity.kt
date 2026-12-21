package org.talkingeye.nvda

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The About screen: the copyright line, an article-style description of the app, the NVDA
 * Indian Community welcome and Telegram link, the creator, version, license and GitHub profile.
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

        column.addView(SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() })
        column.addView(paragraph(getString(R.string.about_copyright)))
        column.addView(heading(getString(R.string.about_app_name)))
        column.addView(detail(getString(R.string.about_beta)))
        column.addView(paragraph(getString(R.string.about_beta_note)))

        column.addView(SettingsControls.sectionHeader(this, getString(R.string.about_section_article)))
        getString(R.string.about_article).split("\n\n").forEach { part ->
            if (part.isNotBlank()) column.addView(paragraph(part.trim()))
        }
        column.addView(paragraph(getString(R.string.about_creator_detail)))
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

        column.addView(SettingsControls.sectionHeader(this, getString(R.string.about_section_community)))
        column.addView(paragraph(getString(R.string.about_community_text)))
        val link = TextView(this).apply {
            text = getString(R.string.about_community_link)
            textSize = 18f
            isFocusable = true
            setPadding(0, SettingsControls.dp(this@AboutActivity, 4), 0, SettingsControls.dp(this@AboutActivity, 8))
            setTextIsSelectable(true)
            movementMethod = LinkMovementMethod.getInstance()
            autoLinkMask = Linkify.WEB_URLS
        }
        column.addView(link)
        column.addView(
            SettingsControls.actionButton(this, getString(R.string.about_open_community)) {
                openUrl(COMMUNITY_URL)
            },
        )

        column.addView(SettingsControls.sectionHeader(this, getString(R.string.about_section_contact)))
        column.addView(linkText(getString(R.string.about_email, EMAIL), Linkify.EMAIL_ADDRESSES))
        column.addView(
            SettingsControls.actionButton(this, getString(R.string.about_open_email)) {
                openUrl("mailto:$EMAIL")
            },
        )
        column.addView(linkText(getString(R.string.about_telegram, TELEGRAM_URL), Linkify.WEB_URLS))
        column.addView(
            SettingsControls.actionButton(this, getString(R.string.about_open_telegram)) {
                openUrl(TELEGRAM_URL)
            },
        )

        val source = TextView(this).apply {
            text = getString(R.string.about_source, GITHUB_URL)
            textSize = 18f
            isFocusable = true
            setPadding(0, SettingsControls.dp(this@AboutActivity, 8), 0, SettingsControls.dp(this@AboutActivity, 8))
            setTextIsSelectable(true)
            movementMethod = LinkMovementMethod.getInstance()
            autoLinkMask = Linkify.WEB_URLS
        }
        column.addView(source)
        column.addView(
            SettingsControls.actionButton(this, getString(R.string.about_open_github)) {
                openUrl(GITHUB_URL)
            },
        )

        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun linkText(text: String, mask: Int): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        isFocusable = true
        setPadding(0, SettingsControls.dp(this@AboutActivity, 4), 0, SettingsControls.dp(this@AboutActivity, 8))
        setTextIsSelectable(true)
        movementMethod = LinkMovementMethod.getInstance()
        autoLinkMask = mask
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (missing: ActivityNotFoundException) {
            Toast.makeText(this, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun heading(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 26f
        isFocusable = true
        setPadding(0, SettingsControls.dp(this@AboutActivity, 4), 0, SettingsControls.dp(this@AboutActivity, 4))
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
        const val COMMUNITY_URL = "https://t.me/nvda11blindsexp11"
        const val EMAIL = "muhammedmuthu888@gmail.com"
        const val TELEGRAM_URL = "https://t.me/Muhammed_musthafarvedappal"
    }
}
