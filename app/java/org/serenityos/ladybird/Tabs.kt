package org.serenityos.ladybird

import android.app.Dialog
import android.content.Intent

class Tabs(private val browser: LadybirdActivity) {
    private companion object {
        const val CLOSED_LIMIT = 20
    }

    private val list = mutableListOf<Tab>()
    private var dialog: Dialog? = null
    private var reported = ""
    private var saving = true
    private val closed = ArrayDeque<String>()
    val canReopen: Boolean get() = closed.isNotEmpty()

    var active: Tab? = null
        private set
    val all: List<Tab> get() = list

    fun restore() {
        val (saved, index) = browser.store.loadTabs()
        saved.forEach { list.add(Tab(browser, it.url, it.title)) }
        list.getOrNull(index)?.let { show(it) }
    }

    fun openInitial(intent: Intent?) {
        openFromIntent(intent)
        if (list.isEmpty())
            newTab()
    }

    fun openFromIntent(intent: Intent?) {
        val text = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.toString()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        val url = Search.resolve(text.take(2000)) ?: return
        if (Store.isWeb(url))
            openInNewTab(url)
        intent?.setAction(Intent.ACTION_MAIN)
    }

    fun save() {
        if (!saving)
            return
        val kept = list.filter { !it.isPrivate }
        browser.store.saveTabs(kept.map { SavedTab(it.url, it.title) }, kept.indexOf(active))
    }

    fun stopSaving() {
        save()
        saving = false
    }

    fun releaseAll() {
        dialog?.dismiss()
        list.forEach { it.close() }
        list.clear()
        active = null
    }

    fun show(tab: Tab) {
        val previous = active
        if (previous !== tab) {
            browser.ui.findBar.close()
            browser.ui.leaveFullscreen(byUser = true)
            previous?.readyImpl?.setVisible(false)
        }
        active = tab
        browser.ui.clearPage()
        if (tab.view == null && tab.url.isNotEmpty() && !tab.crashed)
            tab.load(tab.url)
        if (tab.view != null)
            browser.ui.attach(tab)
        tab.readyImpl?.setVisible(true)
        browser.ui.refresh(tab)
        if (browser.settings.saveMemory)
            list.filter { it !== tab && it !== tab.opener }.forEach { it.onDiscardRequested() }
        report()
    }

    fun changed(tab: Tab) {
        if (tab !== active)
            return
        if (tab.view != null && tab.view?.parent == null)
            browser.ui.attach(tab)
        browser.ui.refresh(tab)
        report()
    }

    fun visited(tab: Tab) {
        if (!tab.isPrivate)
            browser.store.visit(tab.url, tab.title)
    }

    fun newTab(isPrivate: Boolean = false) {
        val tab = Tab(browser, isPrivate = isPrivate)
        list.add(tab)
        show(tab)
        browser.ui.focusAddress()
    }

    fun openInNewTab(url: String, opener: Tab? = null, isPrivate: Boolean = opener?.isPrivate == true) {
        val tab = Tab(browser, opener = opener, isPrivate = isPrivate)
        list.add(tab)
        show(tab)
        tab.load(url)
    }

    fun openFromPage(opener: Tab, activate: Boolean, pageIndex: Long): String? {
        val tab = Tab(browser, "about:blank", opener = opener)
        list.add(tab)
        val view = tab.ensureView(pageIndex)
        if (activate)
            show(tab)
        else
            active?.let { browser.ui.refresh(it) }
        return view.impl.handle
    }

    fun openFromEngine(url: String, activate: Boolean, isPrivate: Boolean) {
        val tab = Tab(browser, url, isPrivate = isPrivate)
        list.add(tab)
        if (activate) {
            show(tab)
        } else {
            tab.load(url)
            active?.let { browser.ui.refresh(it) }
        }
    }

    fun openHere(url: String) {
        active?.let {
            it.load(url)
            show(it)
        }
    }

    fun searchInNewTab(text: String) {
        openInNewTab(Search.url(text.take(500)), active)
    }

    fun close(tab: Tab) {
        val index = list.indexOf(tab)
        if (index < 0)
            return
        val wasActive = tab === active
        if (!tab.isPrivate && Store.isWeb(tab.url)) {
            closed.addLast(tab.url)
            if (closed.size > CLOSED_LIMIT)
                closed.removeFirst()
        }
        tab.close()
        list.removeAt(index)
        if (tab.isPrivate && list.none { it.isPrivate })
            WebViewImplementation.clearPrivateBrowsingData()
        if (wasActive) {
            active = null
            val next = tab.opener?.takeIf { it in list } ?: list.getOrNull(minOf(index, list.size - 1))
            if (next == null) newTab() else show(next)
        } else {
            active?.let { browser.ui.refresh(it) }
        }
        report()
    }

    fun reopen() {
        closed.removeLastOrNull()?.let { openInNewTab(it, isPrivate = false) }
    }

    fun forgetClosed(matches: (String) -> Boolean) {
        closed.removeAll { matches(it) }
    }

    fun crashed(tab: Tab) {
        if (tab !== active)
            return
        browser.ui.showCrash()
        browser.ui.refresh(tab)
    }

    fun reloadCrashed() {
        val tab = active ?: return
        tab.crashed = false
        show(tab)
    }

    fun dismissList() {
        dialog?.dismiss()
    }

    fun showList() {
        var screen: Dialog? = null
        screen = browser.listScreen(browser.getString(R.string.tabs_title), {
            list.map { tab ->
                val title = if (tab.isPrivate) browser.getString(R.string.private_label, tab.label) else tab.label
                Row(
                    (if (tab === active) "● " else "") + title,
                    Store.siteOf(tab.url).orEmpty(),
                    open = {
                        screen?.dismiss()
                        show(tab)
                    },
                    remove = {
                        val last = list.size == 1
                        close(tab)
                        if (last)
                            screen?.dismiss()
                    },
                )
            }
        }, browser.getString(R.string.new_tab_button), {
            screen?.dismiss()
            newTab()
        })
        dialog = screen
    }

    private fun report() {
        val visible = list.filter { !it.isPrivate }
        val viewIds = visible.map { it.readyImpl?.viewId ?: -1L }.toLongArray()
        val current = visible.indexOf(active)
        val summary = "${viewIds.joinToString()}|$current"
        if (visible.isEmpty() || summary == reported)
            return
        reported = summary
        LadybirdActivity.nativeReportWindow(
            1L, false, current >= 0, false, viewIds, current, browser.ui.pageWidth, browser.ui.pageHeight)
    }
}
