package org.serenityos.ladybird

import android.content.Intent
import android.os.Build

class SettingsActivity : ScreenActivity() {
    override val heading = R.string.settings_title
    override val footer = R.string.restart_apply

    override fun onFooter() = browser.restart()

    override fun rows(): List<Row> {
        val settings = browser.settings
        val old = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R
        return listOfNotNull(
            Row(getString(R.string.settings_privacy), getString(R.string.settings_privacy_about), open = {
                startActivity(Intent(this, PrivacyActivity::class.java))
            }, remove = null),
            Row(getString(R.string.permissions_title), getString(R.string.permissions_about), open = {
                startActivity(Intent(this, SitePermissionsActivity::class.java))
            }, remove = null),
            Row(getString(R.string.menu_items_title), getString(R.string.menu_items_hint), open = {
                startActivity(Intent(this, MenuItemsActivity::class.java))
            }, remove = null),
            Row(
                getString(if (settings.cpuPainting) R.string.painting_cpu else R.string.painting_gpu),
                getString(if (old) R.string.painting_about_old else R.string.painting_about),
                open = {
                    settings.cpuPainting = !settings.cpuPainting
                    redraw()
                },
                remove = null,
            ),
            if (settings.cpuPainting) null else toggle(R.string.unsandboxed_gpu, settings.unsandboxedGpu,
                R.string.unsandboxed_gpu_about) {
                settings.unsandboxedGpu = !settings.unsandboxedGpu
            },
            toggle(R.string.jit, settings.jit, R.string.jit_about) {
                settings.jit = !settings.jit
            },
            toggle(R.string.webgl, settings.webgl, R.string.webgl_about) {
                settings.webgl = !settings.webgl
            },
            toggle(R.string.av1, settings.av1, R.string.av1_about) {
                settings.av1 = !settings.av1
            },
            toggle(R.string.save_memory, settings.saveMemory, R.string.save_memory_about) {
                settings.saveMemory = !settings.saveMemory
            },
            toggle(R.string.debug_log, settings.debugLog, R.string.debug_log_about) {
                settings.debugLog = !settings.debugLog
            },
            toggle(R.string.devtools, settings.devTools, R.string.devtools_about) {
                settings.devTools = !settings.devTools
            },
        )
    }
}
