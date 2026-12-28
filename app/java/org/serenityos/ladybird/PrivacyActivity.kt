package org.serenityos.ladybird

import android.app.AlertDialog
import android.app.KeyguardManager
import android.net.Uri
import android.widget.EditText

class PrivacyActivity : ScreenActivity() {
    override val heading = R.string.privacy_title
    override val footer = R.string.restart_apply

    override fun onFooter() = browser.restart()

    override fun rows(): List<Row> {
        val settings = browser.settings
        return listOf(
            toggle(R.string.noise_canvas, settings.noiseCanvas, R.string.noise_canvas_about) {
                settings.noiseCanvas = !settings.noiseCanvas
            },
            toggle(R.string.noise_webgl, settings.noiseWebgl, R.string.noise_webgl_about) {
                settings.noiseWebgl = !settings.noiseWebgl
            },
            toggle(R.string.noise_metrics, settings.noiseMetrics, R.string.noise_metrics_about) {
                settings.noiseMetrics = !settings.noiseMetrics
            },
            toggle(R.string.noise_audio, settings.noiseAudio, R.string.noise_audio_about) {
                settings.noiseAudio = !settings.noiseAudio
            },
            toggle(R.string.strip_tracking, settings.stripTracking, R.string.strip_tracking_about) {
                settings.stripTracking = !settings.stripTracking
            },
            toggle(R.string.block_cookies, settings.blockThirdPartyCookies, R.string.block_cookies_about) {
                settings.blockThirdPartyCookies = !settings.blockThirdPartyCookies
            },
            toggle(R.string.https_only, settings.httpsOnly, R.string.https_only_about) {
                settings.httpsOnly = !settings.httpsOnly
            },
            toggle(R.string.random_agent, settings.randomUserAgent, R.string.random_agent_about) {
                settings.randomUserAgent = !settings.randomUserAgent
            },
            toggle(R.string.auto_timezone, settings.autoTimezone, R.string.auto_timezone_about) {
                settings.autoTimezone = !settings.autoTimezone
            },
            toggle(R.string.hide_gpu, settings.hideGpu, R.string.hide_gpu_about) {
                settings.hideGpu = !settings.hideGpu
            },
            toggle(R.string.hide_fonts, settings.hideFonts, R.string.hide_fonts_about) {
                settings.hideFonts = !settings.hideFonts
            },
            toggle(R.string.lock, settings.lock, R.string.lock_about) { switchLock() },
            Row(getString(R.string.clear_on_exit, getString(settings.clearOnExit.title)), getString(R.string.clear_on_exit_about),
                open = {
                    settings.clearOnExit = ClearOnExit.entries[(settings.clearOnExit.ordinal + 1) % ClearOnExit.entries.size]
                    redraw()
                }, remove = null),
            Row(getString(R.string.keep_sites), settings.keepSites.ifBlank { getString(R.string.keep_sites_about) },
                open = ::editKeptSites, remove = null),
            Row(getString(R.string.dns_row, dnsTitle(settings.dns)), getString(R.string.dns_row_about), open = ::chooseDns,
                remove = null),
            Row(getString(R.string.webrtc_row, getString(settings.webrtc.title)), getString(settings.webrtc.about), open = {
                settings.webrtc = WebRtc.entries[(settings.webrtc.ordinal + 1) % WebRtc.entries.size]
                redraw()
            }, remove = null),
        ) + Fingerprint.entries.map { field ->
            val value = settings.fingerprint(field)
            val state = when {
                value.isNotEmpty() -> R.string.fp_custom
                isSpoofed(field) -> R.string.fp_spoofed
                else -> R.string.fp_real
            }
            Row(getString(state, getString(field.title)),
                value.ifEmpty { getString(R.string.fp_tap) }, open = { editFingerprint(field) }, remove = null)
        }
    }

    private fun isSpoofed(field: Fingerprint): Boolean = when (field) {
        Fingerprint.USER_AGENT, Fingerprint.CORES, Fingerprint.SCREEN -> browser.settings.randomUserAgent
        Fingerprint.GL_VENDOR, Fingerprint.GL_RENDERER -> browser.settings.hideGpu
        Fingerprint.TIMEZONE -> browser.settings.autoTimezone
        Fingerprint.LANGUAGES -> false
    }

    private fun switchLock() {
        val settings = browser.settings
        if (!settings.lock && !getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            toast(getString(R.string.lock_needs_screen_lock), long = true)
            return
        }
        settings.lock = !settings.lock
    }

    private fun dnsTitle(url: String): String =
        if (url.isEmpty()) getString(R.string.dns_system_short) else DNS_SERVERS.firstOrNull { it.second == url }?.first ?: url

    private fun chooseDns() {
        val names = listOf(getString(R.string.dns_system)) + DNS_SERVERS.map { it.first } + getString(R.string.dns_custom)
        AlertDialog.Builder(this)
            .setTitle("DNS")
            .setItems(names.toTypedArray()) { _, which ->
                when (which) {
                    0 -> browser.settings.dns = ""
                    names.size - 1 -> editDns()
                    else -> browser.settings.dns = DNS_SERVERS[which - 1].second
                }
                redraw()
            }
            .show()
    }

    private fun editDns() =
        ask(R.string.dns_custom_title, browser.settings.dns, "https://example.com/dns-query") { url ->
            if (url.startsWith("https://") && Uri.parse(url).host != null)
                browser.settings.dns = url
            else
                toast(getString(R.string.dns_bad_url), long = true)
            Unit
        }

    private fun editKeptSites() =
        ask(R.string.keep_sites, browser.settings.keepSites, "example.com, github.com") { browser.settings.keepSites = it }

    private fun ask(title: Int, current: String, example: String, save: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            hint = example
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                save(input.text.toString().trim())
                redraw()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun editFingerprint(field: Fingerprint) {
        val input = EditText(this).apply {
            setText(browser.settings.fingerprint(field))
            hint = field.example
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle(field.title)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val value = input.text.toString().trim()
                if (value.isEmpty() || field.accepts(value)) {
                    browser.settings.setFingerprint(field, value)
                    redraw()
                } else {
                    toast(getString(R.string.fp_bad, field.example), long = true)
                }
            }
            .setNeutralButton(R.string.fp_reset) { _, _ ->
                browser.settings.setFingerprint(field, "")
                redraw()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private companion object {
        val DNS_SERVERS = listOf(
            "AdGuard" to "https://dns.adguard-dns.com/dns-query",
            "Cloudflare" to "https://cloudflare-dns.com/dns-query",
            "Quad9" to "https://dns.quad9.net/dns-query",
            "Google" to "https://dns.google/dns-query",
        )
    }
}
