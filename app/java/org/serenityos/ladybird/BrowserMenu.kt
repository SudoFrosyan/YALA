package org.serenityos.ladybird

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.PopupMenu

class BrowserMenu(private val browser: LadybirdActivity) {
    companion object {
        val HIDEABLE = listOf(
            R.string.menu_reload, R.string.menu_forward, R.string.menu_find, R.string.menu_private, R.string.menu_reopen,
            R.string.menu_history, R.string.menu_downloads, R.string.menu_extensions, R.string.menu_cookies,
            R.string.menu_clear_data, R.string.menu_desktop_on, R.string.menu_zoom, R.string.menu_console,
            R.string.engine_log, R.string.menu_exit,
        )
    }

    private fun menuKey(title: Int): String = browser.resources.getResourceEntryName(
        when (title) {
            R.string.menu_stop -> R.string.menu_reload
            R.string.menu_desktop_off -> R.string.menu_desktop_on
            else -> title
        },
    )

    fun show(anchor: View) {
        val tab = browser.tabs.active
        val shown = tab?.view != null || tab?.crashed == true
        val items = listOfNotNull<Pair<Int, () -> Unit>>(
            if (tab == null || !shown) null
            else if (tab.isLoading) R.string.menu_stop to { tab.stop() }
            else R.string.menu_reload to { reload(tab) },
            if (tab == null || !tab.canGoForward) null else R.string.menu_forward to { tab.view?.impl?.traverseHistory(1) },
            R.string.menu_find to { browser.ui.findOnPage() },
            R.string.menu_private to { browser.tabs.newTab(true) },
            if (!browser.tabs.canReopen) null else R.string.menu_reopen to { browser.tabs.reopen() },
            R.string.menu_history to { open(HistoryActivity::class.java) },
            R.string.menu_downloads to { open(DownloadsActivity::class.java) },
            R.string.menu_extensions to { browser.extensions.showList() },
            R.string.menu_cookies to { open(CookiesActivity::class.java) },
            R.string.menu_clear_data to { browser.siteData.ask() },
            (if (browser.settings.desktop) R.string.menu_desktop_on else R.string.menu_desktop_off) to { toggleDesktop() },
            R.string.menu_zoom to { showZoom() },
            R.string.menu_console to { openConsole() },
            R.string.menu_settings to { open(SettingsActivity::class.java) },
            R.string.engine_log to { browser.showReport(browser.getString(R.string.engine_log)) },
            if (browser.settings.clearOnExit == ClearOnExit.OFF) null else R.string.menu_exit to { exitAndClear() },
        ).filterNot { browser.settings.isHidden(menuKey(it.first)) }
        val popup = PopupMenu(browser, anchor)
        items.forEachIndexed { index, item -> popup.menu.add(0, index, index, item.first) }
        popup.setOnMenuItemClickListener {
            items[it.itemId].second()
            true
        }
        popup.show()
    }

    private fun reload(tab: Tab) {
        if (tab.crashed)
            browser.tabs.reloadCrashed()
        else
            tab.view?.impl?.reload()
    }

    private fun open(screen: Class<out ScreenActivity>) {
        browser.startActivity(Intent(browser, screen))
    }

    private fun toggleDesktop() {
        val desktop = !browser.settings.desktop
        browser.settings.desktop = desktop
        WebViewImplementation.setMobileUserAgent(!desktop)
        browser.tabs.all.forEach { it.view?.desktopLayout = desktop }
        browser.tabs.active?.view?.impl?.reload()
    }

    private fun showZoom() {
        val view = browser.tabs.active?.view ?: return
        val dialog = AlertDialog.Builder(browser)
            .setTitle(R.string.menu_zoom)
            .setPositiveButton(R.string.zoom_in, null)
            .setNegativeButton(R.string.zoom_out, null)
            .setNeutralButton(R.string.zoom_reset, null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { view.impl.zoom(1) }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { view.impl.zoom(-1) }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { view.impl.zoom(0) }
    }

    private fun openConsole() {
        val view = browser.tabs.active?.view ?: return
        val source = browser.assets.open("eruda.js").bufferedReader().use { it.readText() }
        val script = "(function(){var define,module,exports;if(!window.eruda){$source\n;eruda.init({defaults:{displaySize:45}});eruda.scale(eruda.scale()*0.75)}eruda.show()})();void 0"
        view.loadURL("javascript:" + Uri.encode(script))
    }

    private fun exitAndClear() {
        browser.tabs.stopSaving()
        browser.tabs.releaseAll()
        browser.ui.clearPage()
        browser.siteData.clearForExit()
        browser.window.decorView.postDelayed({
            browser.finishAndRemoveTask()
            Runtime.getRuntime().exit(0)
        }, 1500)
    }
}
